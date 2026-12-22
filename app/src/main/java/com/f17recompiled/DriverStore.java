package com.f17recompiled;

import android.content.Context;
import android.net.Uri;
import android.os.Build;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.FileInputStream;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/** Private, non-executable library for imported Vulkan driver packages. */
public final class DriverStore {
    private static final String PREFS="f17_driver_library";
    private static final String DISPLAY_PREFIX="display:";
    private static final String SELECTED="preferred_profile";
    private static final long MAX_BYTES=512L*1024L*1024L;
    private DriverStore(){}

    public static File directory(Context context) {
        if(context==null)throw new IllegalArgumentException("Context is required");
        File dir=new File(context.getFilesDir(),"drivers");
        if(!dir.isDirectory()&&!dir.mkdirs()&&!dir.isDirectory())throw new IllegalStateException("Cannot create private driver library");
        return dir;
    }

    public static File[] list(Context context) {
        File[] files=directory(context).listFiles(f->f.isFile()&&!f.getName().startsWith(".f17-driver-")&&!f.getName().endsWith(".part"));
        if(files==null)return new File[0];
        Arrays.sort(files,Comparator.comparingLong(File::lastModified).reversed());
        return files;
    }

    public static String importPackage(Context context,Uri uri,String rawName)throws IOException {
        if(context==null||uri==null)throw new IllegalArgumentException("Context and package URI are required");
        String safe=safeName(rawName),ext=extension(safe);
        if(!isAllowedExtension(ext))throw new IOException("Unsupported driver file. Select a .zip, .apk, or ARM64 .so package.");
        File dir=directory(context),temporary=File.createTempFile(".f17-driver-",".part",dir);
        boolean committed=false;
        try {
            long total=0;
            try(InputStream input=context.getContentResolver().openInputStream(uri)) {
                if(input==null)throw new IOException("Cannot open selected driver package");
                try(FileOutputStream output=new FileOutputStream(temporary,false)) {
                    byte[] buffer=new byte[32768];int count;
                    while((count=input.read(buffer))!=-1) {
                        total+=count;if(total>MAX_BYTES)throw new IOException("Driver package exceeds the 512 MiB import limit");
                        output.write(buffer,0,count);
                    }
                    if(total==0)throw new IOException("Driver package is empty");
                    output.flush();output.getFD().sync();
                }
            }
            validatePackage(temporary,ext);
            File target=ModStore.uniqueFile(dir,safe);
            if(!temporary.renameTo(target))throw new IOException("Could not save driver package in private storage");
            committed=true;return target.getName();
        } finally {
            if(!committed&&temporary.exists()) {
                //noinspection ResultOfMethodCallIgnored
                temporary.delete();
            }
        }
    }

    private static void validatePackage(File file,String ext)throws IOException {
        if("so".equals(ext)) {
            try(InputStream input=new FileInputStream(file)) {
                if(!isArm64Elf(input))
                    throw new IOException("The .so file is not a valid 64-bit little-endian ARM64 ELF shared library.");
            }
            return;
        }
        boolean hasArm64Library=false;
        try(ZipFile zip=new ZipFile(file)) {
            java.util.Enumeration<? extends ZipEntry> entries=zip.entries();
            int entryCount=0;
            while(entries.hasMoreElements()) {
                ZipEntry entry=entries.nextElement();
                if(++entryCount>4096)throw new IOException("The driver archive contains too many entries.");
                String path=entry.getName().replace((char)92,'/');
                if(path.startsWith("/")||path.matches("^[A-Za-z]:.*"))
                    throw new IOException("The driver archive contains an unsafe absolute path.");
                for(String part:path.split("/")) {
                    if("..".equals(part))throw new IOException("The driver archive contains an unsafe parent path.");
                }
                if(!entry.isDirectory()&&path.toLowerCase(Locale.ROOT).endsWith(".so")) {
                    try(InputStream library=zip.getInputStream(entry)) {
                        if(isArm64Elf(library))hasArm64Library=true;
                    }
                }
            }
        } catch(IOException invalidArchive) {
            throw new IOException("The selected ZIP/APK is invalid or contains an unreadable entry.",invalidArchive);
        }
        if(!hasArm64Library)
            throw new IOException("The archive does not contain a valid ARM64 ELF .so library.");
    }

    static boolean isArm64Elf(InputStream input)throws IOException {
        byte[] header=new byte[20];
        int offset=0;
        while(offset<header.length) {
            int count=input.read(header,offset,header.length-offset);
            if(count<0)break;
            offset+=count;
        }
        return offset==header.length&&isArm64Elf(header);
    }

    static boolean isArm64Elf(byte[] header) {
        return header!=null&&header.length>=20
                &&(header[0]&0xff)==0x7f&&header[1]=='E'&&header[2]=='L'&&header[3]=='F'
                &&header[4]==2&&header[5]==1
                &&(header[16]&0xff)==3&&header[17]==0
                &&(header[18]&0xff)==183&&header[19]==0;
    }

    public static boolean isAllowedExtension(String extension) {
        if(extension==null)return false;
        String value=extension.toLowerCase(Locale.ROOT);
        return "zip".equals(value)||"apk".equals(value)||"so".equals(value);
    }
    static String extension(String fileName) {
        if(fileName==null)return "";
        int dot=fileName.lastIndexOf('.');
        return dot<0?"":fileName.substring(dot+1).toLowerCase(Locale.ROOT);
    }
    static String safeName(String raw) {
        if(raw==null)raw="custom-driver.zip";
        String name=raw.replace((char)92,'/');int slash=name.lastIndexOf('/');
        if(slash>=0)name=name.substring(slash+1);
        name=name.replaceAll("[^A-Za-z0-9._() -]","_").replace("..","_").trim();
        while(name.startsWith("."))name=name.substring(1);
        if(name.length()>120)name=name.substring(name.length()-120);
        return name.isEmpty()?"custom-driver.zip":name;
    }

    public static String getDisplayName(Context context,String fileName) {
        String value=context.getSharedPreferences(PREFS,Context.MODE_PRIVATE).getString(DISPLAY_PREFIX+fileName,null);
        return value==null||value.trim().isEmpty()?defaultDisplayName(fileName):value;
    }
    static String defaultDisplayName(String fileName) {
        if(fileName==null||fileName.trim().isEmpty())return "Custom driver";
        int dot=fileName.lastIndexOf('.');
        String value=dot>0?fileName.substring(0,dot):fileName;
        return value.length()>48?value.substring(0,48):value;
    }
    static String normalizeDisplayName(String raw) {
        if(raw==null)throw new IllegalArgumentException("Enter a display name.");
        String value=raw.replaceAll("[\\p{Cntrl}]","").trim();
        if(value.isEmpty())throw new IllegalArgumentException("Display name cannot be empty.");
        if(value.length()>48)throw new IllegalArgumentException("Display name must be 48 characters or fewer.");
        return value;
    }
    public static void setDisplayName(Context context,String fileName,String displayName) {
        if(!new File(directory(context),fileName).isFile())throw new IllegalArgumentException("Driver package no longer exists.");
        context.getSharedPreferences(PREFS,Context.MODE_PRIVATE).edit()
                .putString(DISPLAY_PREFIX+fileName,normalizeDisplayName(displayName)).apply();
    }
    public static String getSelected(Context context) {
        String value=context.getSharedPreferences(PREFS,Context.MODE_PRIVATE).getString(SELECTED,"system");
        return value==null?"system":value;
    }
    public static void setSelected(Context context,String id) {
        if(!"system".equals(id)&&!"turnip".equals(id)
                &&(id==null||!id.startsWith("custom:")||!new File(directory(context),id.substring(7)).isFile()))
            throw new IllegalArgumentException("Unknown driver profile.");
        context.getSharedPreferences(PREFS,Context.MODE_PRIVATE).edit().putString(SELECTED,id).apply();
    }
    public static String getSelectedLabel(Context context) {
        String id=getSelected(context);
        if("turnip".equals(id))return "Turnip (preferred profile)";
        return id.startsWith("custom:")?getDisplayName(context,id.substring(7))+" (preferred profile)":"System Vulkan";
    }
    public static String summary(Context context) {
        return "Active: System Vulkan · Preferred: "+getSelectedLabel(context);
    }
    public static boolean delete(Context context,File file) {
        if(file==null||!directory(context).equals(file.getParentFile()))return false;
        boolean deleted=file.delete();
        if(deleted) {
            android.content.SharedPreferences prefs=context.getSharedPreferences(PREFS,Context.MODE_PRIVATE);
            android.content.SharedPreferences.Editor edit=prefs.edit().remove(DISPLAY_PREFIX+file.getName());
            if(("custom:"+file.getName()).equals(prefs.getString(SELECTED,"system")))edit.putString(SELECTED,"system");
            edit.apply();
        }
        return deleted;
    }
    public static boolean isAdrenoDevice() {
        StringBuilder text=new StringBuilder();
        text.append(Build.HARDWARE).append(' ').append(Build.BOARD).append(' ').append(Build.PRODUCT).append(' ').append(Build.MANUFACTURER);
        if(Build.VERSION.SDK_INT>=31)text.append(' ').append(Build.SOC_MODEL).append(' ').append(Build.SOC_MANUFACTURER);
        String value=text.toString().toLowerCase(Locale.ROOT);
        return value.contains("adreno")||value.contains("qualcomm")||value.contains("qcom")||value.contains("snapdragon");
    }
    public static String formatSize(long bytes) {
        if(bytes<1024)return bytes+" B";
        if(bytes<1048576)return String.format(Locale.US,"%.1f KB",bytes/1024.0);
        if(bytes<1073741824L)return String.format(Locale.US,"%.1f MB",bytes/1048576.0);
        return String.format(Locale.US,"%.2f GB",bytes/1073741824.0);
    }
}