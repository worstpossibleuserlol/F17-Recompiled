package com.f17recompiled;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ActivityInfo;
import android.database.Cursor;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import org.json.JSONObject;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends Activity {
    private static final String PREFS = "f17_settings";
    private static final String REPO = "https://github.com/worstpossibleuserlol/F17-Recompiled";
    private static final int BG = 0xFF070707, PANEL = 0xFF111111, WHITE = 0xFFF4F4F4, MUTED = 0xFF929292;
    private SharedPreferences prefs;
    private FrameLayout host;
    private String page = "home", isoName;
    private Uri isoUri, isoCheckUri;
    private RuntimeBridge.Region isoRegion = RuntimeBridge.Region.UNKNOWN;
    private boolean isoAccessValid;
    private boolean isoCheckRunning;
    private boolean autoLaunchPending;
    private final ExecutorService isoExecutor = Executors.newSingleThreadExecutor();
    private final ExecutorService modExecutor = Executors.newSingleThreadExecutor();
    private AlertDialog modImportDialog;
    private static final int PICK_ISO = 1, PICK_MODS = 2, PICK_PROFILE = 3;

    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE);
        Window w = getWindow();
        w.setStatusBarColor(BG); w.setNavigationBarColor(BG);
        prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        // Construct the host before starting the asynchronous ISO inspection.
        // A fast provider response must never try to render into a null host.
        buildShell();
        restoreIso();
        showPage("home");
        // After a successful first launch, reopening F17 boots the saved game
        // directly once the persisted ISO is verified again.
        autoLaunchPending = prefs.getInt("startup", 0) == 1
                && prefs.getBoolean("last_session_started", false)
                && isoUri != null && isoAccessValid;
        if (autoLaunchPending && isoRegion == RuntimeBridge.Region.USA) {
            autoLaunchPending = false;
            launchGame();
        } else if (autoLaunchPending && !isoCheckRunning) {
            verifyIsoAsync(isoUri, false);
        }
    }
    @Override public void onResume() {
        super.onResume();
        if (prefs != null && host != null) {
            Uri beforeUri = isoUri;
            boolean beforeAccess = isoAccessValid;
            restoreIso();
            boolean uriChanged = beforeUri == null ? isoUri != null : !beforeUri.equals(isoUri);
            if ((uriChanged || beforeAccess != isoAccessValid)
                    && ("home".equals(page) || "storage".equals(page))) showPage(page);
        }
    }
    @Override protected void onDestroy() {
        isoExecutor.shutdownNow();
        modExecutor.shutdownNow();
        if (modImportDialog != null) {
            modImportDialog.dismiss();
            modImportDialog = null;
        }
        super.onDestroy();
    }

    private void buildShell() {
        LinearLayout shell = new LinearLayout(this);
        shell.setOrientation(LinearLayout.VERTICAL); shell.setBackgroundColor(BG);
        shell.setPadding(dp(18), dp(9), dp(18), dp(10));
        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        TextView brand = text("F17 RECOMPILED", 18, WHITE, true);
        brand.setLetterSpacing(.06f);
        header.addView(brand, new LinearLayout.LayoutParams(0, dp(40), 1));
        header.addView(text("XBOX 360  /  ANDROID", 10, MUTED, true));
        shell.addView(header);
        View line = new View(this); line.setBackgroundColor(accent());
        shell.addView(line, new LinearLayout.LayoutParams(-1, dp(2)));
        host = new FrameLayout(this);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, 0, 1);
        lp.topMargin = dp(8); shell.addView(host, lp);
        setContentView(shell);
    }
    private void showPage(String name) {
        page = name;
        View v;
        switch (name) {
            case "settings": v = settings(); break;
            case "graphics": v = graphics(); break;
            case "scaling": v = scaling(); break;
            case "framegen": v = frameGeneration(); break;
            case "drivers": v = drivers(); break;
            case "performance": v = performance(); break;
            case "controls": v = controls(); break;
            case "audio": v = audio(); break;
            case "storage": v = storage(); break;
            case "mods": v = mods(); break;
            case "diagnostics": v = diagnostics(); break;
            case "customize": v = customize(); break;
            case "about": v = about(); break;
            default: page = "home"; v = home();
        }
        host.removeAllViews();
        host.addView(v, new FrameLayout.LayoutParams(-1, -1));
        v.setAlpha(0f); v.setTranslationY(dp(3));
        v.animate().alpha(1f).translationY(0f).setDuration(prefs.getBoolean("motion", true) ? 150 : 0).start();
    }
    private View home() {
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.HORIZONTAL); body.setPadding(dp(8), dp(8), dp(8), dp(3));
        LinearLayout identity = new LinearLayout(this);
        identity.setGravity(Gravity.CENTER); identity.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams left = new LinearLayout.LayoutParams(0, -1, .9f);
        left.rightMargin = dp(20); body.addView(identity, left);
        ImageView art = new ImageView(this); art.setImageResource(R.mipmap.ic_launcher);
        art.setScaleType(ImageView.ScaleType.FIT_CENTER);
        identity.addView(art, new LinearLayout.LayoutParams(dp(150), dp(150)));
        TextView title = text("FIFA 17", 25, WHITE, true); title.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(-1, -2); tp.topMargin = dp(8);
        identity.addView(title, tp);
        TextView region = text("XBOX 360  ·  USA REGION", 10, MUTED, true);
        region.setGravity(Gravity.CENTER); identity.addView(region);
        TextView status = text(isoStatus(), 10, accent(), true);
        status.setGravity(Gravity.CENTER); status.setPadding(dp(8), dp(8), dp(8), dp(8));
        identity.addView(status);
        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.VERTICAL); actions.setGravity(Gravity.CENTER_VERTICAL);
        body.addView(actions, new LinearLayout.LayoutParams(0, -1, 1.1f));
        boolean canLaunch = isoUri != null && isoAccessValid
                && isoRegion == RuntimeBridge.Region.USA
                && RuntimeBridge.isReady(this);
        action(actions, "LAUNCH", canLaunch ? "Start FIFA 17" : launchBlockedReason(),
                canLaunch, this::launchGame);
        action(actions, "IMPORT ISO", "FIFA 17 Xbox 360 · USA .iso only", true, this::pickIso);
        action(actions, "CUSTOMIZE", "Interface appearance and behaviour", true, () -> showPage("customize"));
        action(actions, "SETTINGS", "Graphics, drivers, controllers, mods and more", true, () -> showPage("settings"));
        action(actions, "ABOUT", "Project information and repository", true, () -> showPage("about"));
        return body;
    }
    private void action(LinearLayout parent, String title, String detail, boolean enabled, Runnable click) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL); row.setPadding(dp(12), dp(7), dp(12), dp(7));
        row.setBackground(panel(enabled));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, 0, 1); p.bottomMargin = dp(6);
        parent.addView(row, p);
        View bar = new View(this); bar.setBackgroundColor(enabled ? accent() : 0xFF363636);
        row.addView(bar, new LinearLayout.LayoutParams(dp(3), -1));
        LinearLayout labels = new LinearLayout(this); labels.setOrientation(LinearLayout.VERTICAL);
        labels.setPadding(dp(12), 0, 0, 0);
        row.addView(labels, new LinearLayout.LayoutParams(0, -2, 1));
        labels.addView(text(title, 14, enabled ? WHITE : 0xFF777777, true));
        TextView sub = text(detail, 10, MUTED, false); sub.setMaxLines(1); labels.addView(sub);
        row.addView(text(enabled ? "›" : "—", 22, enabled ? accent() : 0xFF666666, false));
        if (enabled) row.setOnClickListener(v -> click.run()); else row.setEnabled(false);
    }
    private View settings() {
        LinearLayout l = page("SETTINGS", "Runtime and device configuration.");
        row(l,"DISPLAY & GRAPHICS","Game resolution, VSync and aspect ratio",()->showPage("graphics"));
        row(l,"LOSSLESS-STYLE SCALING","FidelityFX FSR upscaling and CAS sharpening",()->showPage("scaling"));
        row(l,"FRAME GENERATION","Unavailable in the current Android runtime",()->showPage("framegen"));
        row(l,"DRIVERS","Vulkan detection and user driver profiles",()->showPage("drivers"));
        row(l,"PERFORMANCE","CPU workers, shader cache and performance overlay",()->showPage("performance"));
        row(l,"CONTROLS","Gamepad, touchscreen and vibration",()->showPage("controls"));
        row(l,"AUDIO","Output mode, latency and volume",()->showPage("audio"));
        row(l,"STORAGE","ISO access, imported files and cache",()->showPage("storage"));
        row(l,"MODS","Import and organize Xbox 360 mod files",()->showPage("mods"));
        row(l,"DIAGNOSTICS","Device, Vulkan and runtime status",()->showPage("diagnostics"));
        return scroll(l);
    }
    private View graphics() {
        LinearLayout l=page("DISPLAY & GRAPHICS","Game output settings for the Xenia Vulkan runtime.");
        section(l,"GAME RENDERING");
        choice(l,"INTERNAL RESOLUTION","internal_resolution",
                new String[]{"640 × 480","800 × 600","1024 × 768","1280 × 720",
                        "1360 × 768","1440 × 900","1680 × 1050","1920 × 1080"},3);
        choice(l,"FPS CAP","fps",new String[]{"30 FPS","60 FPS"},0);
        toggle(l,"VSYNC","vsync",true);
        section(l,"SCREEN");
        choice(l,"ASPECT RATIO","ratio",new String[]{"Auto","16:9","16:10","Stretch"},0);
        row(l,"UPSCALE & SHARPEN","FidelityFX output scaling options",()->showPage("scaling"));
        row(l,"FRAME GENERATION","Not supported by this Xenia Android backend",()->showPage("framegen"));
        note(l,"Lower internal resolutions can reduce GPU load. FSR and CAS affect the final image after the game renders.");
        return scroll(l);
    }
    private View scaling() {
        LinearLayout l=page("LOSSLESS-STYLE SCALING","Native Vulkan output upscaling and sharpening.");
        section(l,"OUTPUT FILTER");
        choice(l,"UPSCALE MODE","output_scaler",
                new String[]{"Bilinear (Off)","AMD FidelityFX FSR","AMD FidelityFX CAS"},1);
        choice(l,"FSR SHARPNESS","fsr_sharpness",
                new String[]{"Sharp","Balanced","Soft","Very soft"},1);
        choice(l,"CAS SHARPNESS","cas_sharpness",
                new String[]{"Off","Low","Medium","High","Maximum"},2);
        toggle(l,"OUTPUT DITHERING","output_dither",true);
        note(l,"FSR uses Xenia's built-in EASU + RCAS Vulkan passes. CAS adds adaptive sharpening. These are spatial image filters, not the separate Lossless Scaling desktop app and not frame generation.");
        row(l,"RESET SCALING","Restore FSR defaults",()->new AlertDialog.Builder(this)
                .setTitle("Reset scaling settings?")
                .setNegativeButton("CANCEL",null)
                .setPositiveButton("RESET",(d,w)->{
                    prefs.edit().putInt("output_scaler",1).putInt("fsr_sharpness",1)
                            .putInt("cas_sharpness",2).putBoolean("output_dither",true).apply();
                    showPage("scaling");
                }).show());
        return scroll(l);
    }
    private View frameGeneration() {
        LinearLayout l=page("FRAME GENERATION","Status: unavailable in the current runtime.");
        row(l,"FRAME GENERATION","OFF · synthetic frames are not being generated",()->info(
                "Frame generation unavailable",
                "The current Xenia Android Vulkan presenter has spatial upscaling and sharpening, but no motion-vector or optical-flow frame-interpolation pipeline. Enabling a switch here would not create real frames."));
        row(l,"2× FRAME GENERATION","Not available",()->info("Not available",
                "A compatible frame-interpolation backend must be implemented and validated before this option can be enabled."));
        row(l,"3× FRAME GENERATION","Not available",()->info("Not available",
                "The current runtime cannot synthesize intermediate frames."));
        note(l,"A 120 Hz display refresh rate does not by itself generate extra game frames. This page will only offer working modes when the native renderer supports them.");
        return scroll(l);
    }
    private void section(LinearLayout parent,String label) {
        TextView heading=text(label,10,accent(),true);
        heading.setLetterSpacing(.08f);
        heading.setPadding(dp(4),dp(8),dp(4),dp(6));
        parent.addView(heading,new LinearLayout.LayoutParams(-1,-2));
    }
    private View drivers() {
        LinearLayout l=page("DRIVERS","Profiles only; F17 does not replace Android system drivers.");
        choice(l,"DRIVER PROFILE","driver",new String[]{"Auto-detect","System Vulkan","Runtime-managed"},0);
        row(l,"IMPORT DRIVER CONFIGURATION (.JSON)","Store a validated JSON profile",this::pickProfile);
        row(l,"VULKAN CAPABILITY",vulkan(),()->info("Vulkan",vulkan()));
        note(l,"Native .so driver installers are not accepted. A profile only works when the runtime supports it.");
        return scroll(l);
    }
    private View performance() {
        LinearLayout l=page("PERFORMANCE","Saved values for future runtime integration.");
        choice(l,"CPU WORKERS","workers",new String[]{"Auto","2","4","6"},0);
        toggle(l,"SHADER CACHE","shader_cache",true);
        toggle(l,"ASYNC SHADER COMPILATION","async_shader",true);
        toggle(l,"PERFORMANCE OVERLAY","overlay",false);
        toggle(l,"KEEP SCREEN AWAKE","keep_awake",true);
        return scroll(l);
    }
    private View controls() {
        LinearLayout l=page("CONTROLS","Input preferences for a compatible game session.");
        toggle(l,"TOUCH CONTROLS","touch",true);
        row(l,"CUSTOMIZE TOUCH LAYOUT","Move and save each Xbox 360 control",()->info("Customize touch gamepad","During gameplay, double-tap the Guide button. Drag a control to move it, then tap Done in the upper-right. Positions are saved automatically."));
        row(l,"RESET TOUCH LAYOUT","Restore the original Xbox 360 button positions",()->new AlertDialog.Builder(this)
                .setTitle("Reset touch layout?")
                .setMessage("All custom button positions will return to their default locations.")
                .setNegativeButton("CANCEL",null)
                .setPositiveButton("RESET",(d,w)->{
                    org.adars.xeo.emulator.TouchControllerOverlay.resetSavedLayout(this);
                    Toast.makeText(this,"Touch layout reset",Toast.LENGTH_SHORT).show();
                    showPage("controls");
                }).show());
        return scroll(l);
    }
    private View audio() {
        LinearLayout l=page("AUDIO","Sound preferences for the runtime.");
        choice(l,"OUTPUT MODE","audio_mode",new String[]{"Auto","Low latency","Compatibility"},0);
        choice(l,"LATENCY","audio_latency",new String[]{"Low","Balanced","Stable"},1);
        choice(l,"VOLUME","audio_volume",new String[]{"25%","50%","75%","100%"},3);
        toggle(l,"MUTE IN BACKGROUND","mute_background",true);
        return scroll(l);
    }
    private View storage() {
        LinearLayout l=page("STORAGE","The ISO stays where it is. F17 keeps its document access grant.");
        row(l,"CURRENT ISO",isoUri==null?"None imported":isoName+" · "+(readable(isoUri)?"accessible":"access lost"),
                ()->info("ISO",isoStatus()+"\nRegion verification requires the runtime."));
        row(l,"CHANGE ISO","Choose another FIFA 17 Xbox 360 USA image",this::pickIso);
        row(l,"FORGET ISO","Remove saved reference, never the original file",this::forgetIso);
        row(l,"CLEAR TEMPORARY CACHE","Leaves imported ISO and mods untouched",this::clearCache);
        return scroll(l);
    }
    private View mods() {
        LinearLayout l=page("MOD LIBRARY","Import your own Xbox 360 mod files.");
        row(l,"IMPORT MOD FILES","Select multiple files from your device",this::pickMods);
        File[] items=ModStore.list(this);
        if(items.length==0) note(l,"No mods imported.");
        for(File item:items) {
            final File mod=item;
            row(l,mod.getName(),(ModStore.isSelected(this,mod)?"Selected":"Not selected")+" · "+ModStore.formatSize(mod.length()),
                    ()->modActions(mod));
        }
        note(l,"Imports are copied into F17 private storage. They are never executed, extracted or written into your ISO. Selection is saved; actual mounting requires a compatible runtime mod loader.");
        return scroll(l);
    }
    private void modActions(File f) {
        String label=ModStore.isSelected(this,f)?"Deselect for next session":"Select for next session";
        new AlertDialog.Builder(this).setTitle(f.getName()).setItems(new String[]{label,"Delete imported copy"},(d,w)->{
            if(w==0) { ModStore.setSelected(this,f,!ModStore.isSelected(this,f)); showPage("mods"); }
            else new AlertDialog.Builder(this).setTitle("Delete imported copy?")
                    .setMessage("Your original mod file will not be affected.")
                    .setNegativeButton("CANCEL",null).setPositiveButton("DELETE",(a,b)->{ModStore.delete(this,f);showPage("mods");}).show();
        }).show();
    }
    private View diagnostics() {
        LinearLayout l=page("DIAGNOSTICS","Read-only device checks.");
        row(l,"DEVICE",Build.MANUFACTURER+" "+Build.MODEL,()->info("Device",Build.MANUFACTURER+" "+Build.MODEL+"\n"+Build.HARDWARE));
        row(l,"ANDROID",Build.VERSION.RELEASE+" · API "+Build.VERSION.SDK_INT,()->{});
        row(l,"PRIMARY ABI",Build.SUPPORTED_ABIS.length==0?"Unknown":Build.SUPPORTED_ABIS[0],()->{});
        row(l,"VULKAN",vulkan(),()->info("Vulkan",vulkan()));
        row(l,"RUNTIME",RuntimeBridge.isReady(this)?"Requirements met · not boot-tested":"Unavailable",()->info("Runtime",RuntimeBridge.unavailableReason(this)));
        row(l,"ISO",isoStatus(),()->{});
        return scroll(l);
    }
    private View customize() {
        LinearLayout l=page("CUSTOMIZE","Traditional gaming UI. Keep it simple.");
        choice(l,"THEME","theme",new String[]{"Classic Black","Charcoal"},0);
        choice(l,"ACCENT COLOUR","accent",new String[]{"Red","FIFA Yellow","Blue","White"},0);
        choice(l,"LAYOUT DENSITY","density",new String[]{"Comfortable","Compact"},0);
        choice(l,"BUTTON SHAPE","shape",new String[]{"Square","Slightly rounded"},1);
        toggle(l,"MENU ANIMATIONS","motion",true);
        toggle(l,"INTERFACE SOUNDS","ui_sounds",false);
        toggle(l,"SHOW FPS COUNTER","show_fps",true);
        choice(l,"STARTUP BEHAVIOUR","startup",new String[]{"Open menu","Resume last game"},0);
        row(l,"RESTORE DEFAULTS","Reset settings; keep ISO and imported mods",this::restoreDefaults);
        return scroll(l);
    }
    private View about() {
        LinearLayout l=page("ABOUT","An independent Android project.");
        row(l,"APP NAME","F17 Recompiled",()->{});
        row(l,"VERSION","0.2.0-alpha · Android ARM64 target",()->{});
        row(l,"GITHUB REPOSITORY","worstpossibleuserlol/F17-Recompiled",()->openUrl(REPO));
        row(l,"RUNTIME RESEARCH","Xeo / Xenia Canary · third-party project",()->openUrl("https://github.com/chuckstation/xeo"));
        note(l,"F17 Recompiled is not affiliated with or endorsed by EA, Microsoft or Xbox. FIFA and Xbox trademarks belong to their respective owners. Use legally obtained game files and mods you have permission to use.");
        return scroll(l);
    }
    private LinearLayout page(String title,String subtitle) {
        LinearLayout l=new LinearLayout(this); l.setOrientation(LinearLayout.VERTICAL); l.setPadding(dp(8),dp(7),dp(8),dp(4));
        LinearLayout heading=new LinearLayout(this); heading.setGravity(Gravity.CENTER_VERTICAL);
        TextView h=text(title,18,WHITE,true); h.setLetterSpacing(.04f);
        heading.addView(h,new LinearLayout.LayoutParams(0,-2,1));
        if(!"home".equals(page)) {
            TextView back=text("‹  BACK",10,accent(),true);
            back.setPadding(dp(12),dp(8),dp(12),dp(8));
            back.setBackground(panel(true));
            back.setOnClickListener(v->navigateBack());
            heading.addView(back);
        }
        l.addView(heading);
        TextView s=text(subtitle,10,MUTED,false); LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);
        p.topMargin=dp(5);p.bottomMargin=dp(10);l.addView(s,p);return l;
    }
    private View scroll(LinearLayout content) {
        ScrollView s=new ScrollView(this);s.setFillViewport(true);s.setClipToPadding(false);
        s.addView(content,new ScrollView.LayoutParams(-1,-2));return s;
    }
    private void row(LinearLayout parent,String title,String detail,Runnable click) {
        LinearLayout r=new LinearLayout(this);r.setOrientation(LinearLayout.VERTICAL);
        r.setPadding(dp(12),dp(prefs.getInt("density",0)==1?7:10),dp(12),dp(9));r.setBackground(panel(true));
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.bottomMargin=dp(6);parent.addView(r,p);
        r.addView(text(title,12,WHITE,true));TextView d=text(detail,10,MUTED,false);
        LinearLayout.LayoutParams dp=new LinearLayout.LayoutParams(-1,-2);dp.topMargin=dp(2);r.addView(d,dp);
        r.setOnClickListener(v->click.run());
    }
    private void note(LinearLayout l,String message) {
        TextView t=text(message,10,MUTED,false);t.setPadding(dp(5),dp(8),dp(5),dp(10));l.addView(t);
    }
    private void choice(LinearLayout l,String title,String key,String[] values,int fallback) {
        int selected=prefs.getInt(key,fallback);if(selected<0||selected>=values.length)selected=fallback;
        row(l,title,values[selected],()->{
            int current=prefs.getInt(key,fallback);if(current<0||current>=values.length)current=fallback;
            new AlertDialog.Builder(this).setTitle(title).setSingleChoiceItems(values,current,(d,w)->{
                prefs.edit().putInt(key,w).apply();d.dismiss();showPage(page);
            }).setNegativeButton("CLOSE",null).show();
        });
    }
    private void toggle(LinearLayout l,String title,String key,boolean fallback) {
        boolean on=prefs.getBoolean(key,fallback);
        row(l,title,on?"ON":"OFF",()->{prefs.edit().putBoolean(key,!prefs.getBoolean(key,fallback)).apply();showPage(page);});
    }
    private void pickIso() {
        // Opening the picker is an explicit return to the launcher, not a
        // request to automatically resume a previous session.
        autoLaunchPending = false;
        prefs.edit().putBoolean("last_session_started", false).apply();
        Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.addCategory(Intent.CATEGORY_OPENABLE);i.setType("*/*");
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        startActivityForResult(i,PICK_ISO);
    }
    private void pickMods() {
        Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.addCategory(Intent.CATEGORY_OPENABLE);i.setType("*/*");
        i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE,true);i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        startActivityForResult(i,PICK_MODS);
    }
    private void pickProfile() {
        Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.addCategory(Intent.CATEGORY_OPENABLE);i.setType("application/json");
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);startActivityForResult(i,PICK_PROFILE);
    }
    @Override protected void onActivityResult(int request,int result,Intent data) {
        super.onActivityResult(request,result,data);
        if(result!=RESULT_OK||data==null){if(request==PICK_ISO)showPage("home");return;}
        if(request==PICK_ISO&&data.getData()!=null) importIso(data.getData(),data.getFlags());
        else if(request==PICK_MODS) importMods(data);
        else if(request==PICK_PROFILE&&data.getData()!=null) importProfile(data.getData());
    }
    private void importIso(Uri uri,int flags) {
        String name=displayName(uri);
        if(name==null||!name.toLowerCase(Locale.ROOT).endsWith(".iso")) {
            info("Wrong file type","Select the FIFA 17 Xbox 360 USA-region .iso. The menu remains open.");
            showPage("home");
            return;
        }
        boolean persisted = false;
        int readGrant = flags & Intent.FLAG_GRANT_READ_URI_PERMISSION;
        if (readGrant != 0) {
            try {
                getContentResolver().takePersistableUriPermission(uri, readGrant);
                for (android.content.UriPermission permission
                        : getContentResolver().getPersistedUriPermissions()) {
                    if (uri.equals(permission.getUri()) && permission.isReadPermission()) {
                        persisted = true;
                        break;
                    }
                }
            } catch (SecurityException ignored) {
                // The picker/provider did not grant a durable document permission.
            }
        }
        if (!persisted || !readable(uri)) {
            if (persisted) {
                try {
                    getContentResolver().releasePersistableUriPermission(uri, readGrant);
                } catch (SecurityException ignored) {
                    // The provider may have revoked the grant while validation ran.
                }
            }
            info("File access failed",
                    "F17 could not retain permanent read access to this ISO. "
                            + "Choose it again from Android's system file picker.");
            showPage("home");
            return;
        }

        // The new selection is durable and readable; release the previous
        // document grant so repeated ISO changes do not accumulate permissions.
        if (isoUri != null && !isoUri.equals(uri)) {
            try {
                getContentResolver().releasePersistableUriPermission(
                        isoUri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
            } catch (SecurityException ignored) {
                // The old document may already have revoked its grant.
            }
        }
        isoUri=uri;
        isoName=name;
        isoAccessValid=true;
        isoRegion=RuntimeBridge.Region.UNKNOWN;
        prefs.edit().putString("iso_uri",uri.toString()).putString("iso_name",name)
                .putBoolean("last_session_started",false).apply();
        showPage("home");
        verifyIsoAsync(uri, true);
    }
    private void importMods(Intent data) {
        final List<Uri> selected = new ArrayList<>();
        if (data.getClipData() != null) {
            for (int i = 0; i < data.getClipData().getItemCount(); i++) {
                Uri uri = data.getClipData().getItemAt(i).getUri();
                if (uri != null && !selected.contains(uri)) selected.add(uri);
            }
        } else if (data.getData() != null) {
            selected.add(data.getData());
        }
        if (selected.isEmpty()) {
            info("Mod import", "No files were selected.");
            showPage("mods");
            return;
        }

        final List<String> names = new ArrayList<>();
        for (Uri uri : selected) {
            String name = displayName(uri);
            names.add(name == null || name.trim().isEmpty() ? "Unknown file" : name);
        }

        modImportDialog = new AlertDialog.Builder(this)
                .setTitle("IMPORTING MODS")
                .setMessage("Copying " + selected.size()
                        + " file(s) into F17 private storage. Keep the app open.")
                .setCancelable(false)
                .create();
        modImportDialog.show();

        modExecutor.execute(() -> {
            int imported = 0;
            StringBuilder failures = new StringBuilder();
            for (int i = 0; i < selected.size(); i++) {
                try {
                    ModStore.importFile(getApplicationContext(), selected.get(i));
                    imported++;
                } catch (Exception e) {
                    if (failures.length() < 2400) {
                        String reason = e.getMessage();
                        failures.append(names.get(i)).append(": ")
                                .append(reason == null ? "Import failed" : reason)
                                .append("\n");
                    }
                }
            }

            final int completed = imported;
            final String failed = failures.toString();
            runOnUiThread(() -> {
                if (modImportDialog != null) {
                    modImportDialog.dismiss();
                    modImportDialog = null;
                }
                if (isFinishing() || isDestroyed()) return;
                String message = completed + " mod file(s) imported.";
                if (!failed.isEmpty()) message += "\nSkipped:\n" + failed;
                info("Mod import", message);
                showPage("mods");
            });
        });
    }
    private void importProfile(Uri uri) {
        String name=displayName(uri);
        if(name==null||!name.toLowerCase(Locale.ROOT).endsWith(".json")){info("Unsupported profile","Only JSON configuration profiles are accepted.");return;}
        File dir=new File(getFilesDir(),"driver-profiles");
        if(!dir.exists()&&!dir.mkdirs()){info("Import failed","Cannot create private profile folder.");return;}
        String safe=name.replaceAll("[^A-Za-z0-9._-]","_");
        if(safe.isEmpty()||safe.startsWith("."))safe="driver-profile.json";
        File outFile=new File(dir,safe);
        if(outFile.exists()) {
            String stem=safe.substring(0,safe.length()-5);
            int suffix=2;
            do { outFile=new File(dir,stem+" ("+(suffix++)+").json"); }
            while(outFile.exists()&&suffix<10000);
            if(outFile.exists()){info("Import failed","Too many profiles with this filename.");return;}
        }
        try(InputStream in=getContentResolver().openInputStream(uri)) {
            if(in==null)throw new IllegalStateException("Cannot open profile");
            java.io.ByteArrayOutputStream bytes=new java.io.ByteArrayOutputStream();
            byte[] b=new byte[4096];int n;long total=0;
            while((n=in.read(b))!=-1){total+=n;if(total>1048576)throw new IllegalArgumentException("Profile exceeds 1 MiB");bytes.write(b,0,n);}
            if(total==0)throw new IllegalArgumentException("Profile is empty");
            String json=bytes.toString("UTF-8");
            new JSONObject(json);
            try(FileOutputStream out=new FileOutputStream(outFile,false)){out.write(bytes.toByteArray());out.getFD().sync();}
            info("Profile imported","Validated JSON stored privately. Runtime profile support is still required.");
        } catch(Exception e){
            //noinspection ResultOfMethodCallIgnored
            outFile.delete();
            info("Profile import failed",e.getMessage()==null?"Invalid JSON":e.getMessage());
        }
    }
    private void verifyIsoAsync(Uri uri, boolean showResult) {
        if(uri==null || (isoCheckRunning && uri.equals(isoCheckUri)))return;
        isoCheckRunning=true;
        isoCheckUri=uri;
        isoExecutor.execute(() -> {
            RuntimeBridge.Region result=RuntimeBridge.inspectIso(getApplicationContext(),uri);
            runOnUiThread(() -> {
                if(uri.equals(isoCheckUri))isoCheckRunning=false;
                if(isFinishing() || isDestroyed() || !uri.equals(isoUri))return;
                isoRegion=result;
                if("home".equals(page))showPage("home");
                if (autoLaunchPending) {
                    autoLaunchPending = false;
                    if (result == RuntimeBridge.Region.USA) {
                        launchGame();
                    } else {
                        prefs.edit().putBoolean("last_session_started", false).apply();
                        info("Automatic launch stopped",
                                "The saved image is no longer verified as FIFA 17 USA. "
                                        + "Check the ISO from the main menu.");
                    }
                }
                if(showResult) {
                    if(result==RuntimeBridge.Region.USA)
                        info("ISO verified",isoName+"\nFIFA 17 NTSC-U metadata verified.");
                    else if(result==RuntimeBridge.Region.OTHER)
                        info("Wrong game or region","F17 requires the FIFA 17 Xbox 360 title ID and NTSC-U region.");
                    else
                        info("ISO not verified","The image could not be fully checked. Launch remains disabled.");
                }
            });
        });
    }

    private void restoreIso() {
        String stored=prefs.getString("iso_uri",null);
        if(stored==null){
            isoUri=null;
            isoName=null;
            isoAccessValid=false;
            isoRegion=RuntimeBridge.Region.UNKNOWN;
            return;
        }
        Uri u=Uri.parse(stored);
        isoUri=u;
        isoName=prefs.getString("iso_name",displayName(u));
        // A transient provider read failure must not erase the user's saved URI
        // or release its persisted permission. Keep the reference and expose an
        // access-lost state so the user can reselect the same document.
        isoAccessValid=hasPersistedReadGrant(u) && readable(u);
        if(isoAccessValid) {
            if(isoRegion==RuntimeBridge.Region.UNKNOWN)verifyIsoAsync(u,false);
        } else {
            isoRegion=RuntimeBridge.Region.UNKNOWN;
        }
    }
    private boolean hasPersistedReadGrant(Uri uri) {
        for(android.content.UriPermission permission:getContentResolver().getPersistedUriPermissions()) {
            if(uri.equals(permission.getUri()) && permission.isReadPermission())return true;
        }
        return false;
    }
    private String displayName(Uri u) {
        try(Cursor c=getContentResolver().query(u,null,null,null,null)){
            if(c!=null&&c.moveToFirst()){int i=c.getColumnIndex(OpenableColumns.DISPLAY_NAME);if(i>=0)return c.getString(i);}
        }catch(Exception ignored){}
        return u.getLastPathSegment();
    }
    private boolean readable(Uri u) {
        if(u==null)return false;
        try(InputStream in=getContentResolver().openInputStream(u)){return in!=null;}
        catch(Exception e){return false;}
    }
    private void forgetIso() {
        if(isoUri==null){info("No ISO","There is no saved image to forget.");return;}
        new AlertDialog.Builder(this).setTitle("Forget imported ISO?")
                .setMessage("Only F17's saved reference will be removed. The original file stays untouched.")
                .setNegativeButton("CANCEL",null).setPositiveButton("FORGET",(d,w)->{clearIso();showPage("storage");}).show();
    }
    private void clearIso() {
        autoLaunchPending = false;
        if(isoUri!=null)try{getContentResolver().releasePersistableUriPermission(isoUri,Intent.FLAG_GRANT_READ_URI_PERMISSION);}catch(Exception ignored){}
        isoUri=null;isoName=null;isoAccessValid=false;isoRegion=RuntimeBridge.Region.UNKNOWN;
        prefs.edit().remove("iso_uri").remove("iso_name").putBoolean("last_session_started",false).apply();
    }
    private void clearCache() {
        File[] files=getCacheDir().listFiles();
        if(files!=null)for(File f:files)deleteTree(f);
        info("Cache cleared","Temporary cache removed. ISO and imported mods were kept.");showPage("storage");
    }
    private static void deleteTree(File f) {
        if(f.isDirectory()){File[] c=f.listFiles();if(c!=null)for(File x:c)deleteTree(x);}
        //noinspection ResultOfMethodCallIgnored
        f.delete();
    }
    private void launchGame() {
        if(isoUri==null) {
            showPage("home");
            info("No ISO imported","Choose the FIFA 17 Xbox 360 USA image first.");
            return;
        }
        if(!isoAccessValid || !readable(isoUri)) {
            isoAccessValid=false;
            showPage("home");
            info("ISO access lost","F17 kept the saved file reference, but Android could not open it. Re-import the document to restore access.");
            return;
        }
        if(isoRegion!=RuntimeBridge.Region.USA) {
            if(!isoCheckRunning)verifyIsoAsync(isoUri,true);
            info("ISO verification pending","F17 must verify the FIFA 17 USA image before launching.");
            showPage("home");
            return;
        }
        if(!RuntimeBridge.isReady(this)) {
            prefs.edit().putBoolean("last_session_started",false).apply();
            info("Runtime unavailable",RuntimeBridge.unavailableReason(this));
            return;
        }
        if(RuntimeBridge.launch(this,isoUri,prefs)) {
            prefs.edit().putBoolean("last_session_started",true).apply();
        } else {
            prefs.edit().putBoolean("last_session_started",false).apply();
            info("Launch failed","The native runtime could not be started. Check Diagnostics.");
        }
    }

    private String launchBlockedReason() {
        if(isoUri==null) return "Import the FIFA 17 USA ISO first";
        if(!isoAccessValid) return "ISO access lost · re-import the document";
        RuntimeBridge.Region region=isoRegion;
        if(region==RuntimeBridge.Region.OTHER) return "Wrong game or region · FIFA 17 USA required";
        if(region!=RuntimeBridge.Region.USA) return "USA region not verified";
        if(!RuntimeBridge.isReady(this)) return RuntimeBridge.unavailableReason(this);
        return "Ready";
    }

    private String isoStatus() {
        if(isoUri==null)return "NO ISO IMPORTED";
        if(!isoAccessValid)return "ACCESS LOST · RE-IMPORT";
        RuntimeBridge.Region r=isoRegion;
        if(r==RuntimeBridge.Region.USA)return "USA REGION VERIFIED";
        if(r==RuntimeBridge.Region.OTHER)return "WRONG GAME/REGION · FIFA 17 USA REQUIRED";
        return "IMPORTED · USA REGION CHECK PENDING";
    }
    private String vulkan() {
        for(android.content.pm.FeatureInfo f:getPackageManager().getSystemAvailableFeatures())
            if("android.hardware.vulkan.version".equals(f.name))return String.format(Locale.US,"Vulkan · 0x%08X",f.version);
        return "Vulkan version not reported by Android";
    }
    private void restoreDefaults() {
        new AlertDialog.Builder(this).setTitle("Restore defaults?")
                .setMessage("Resets settings only. ISO selection and imported mods remain untouched.")
                .setNegativeButton("CANCEL",null).setPositiveButton("RESTORE",(d,w)->{
                    String uri=prefs.getString("iso_uri",null), name=prefs.getString("iso_name",null);
                    autoLaunchPending = false;
                    prefs.edit().clear().putString("iso_uri",uri).putString("iso_name",name).apply();
                    showPage("customize");
                }).show();
    }
    private int accent() {
        switch(prefs.getInt("accent",0)){
            case 1:return 0xFFFFD900;
            case 2:return 0xFF4D9BFF;
            case 3:return 0xFFF1F1F1;
            default:return 0xFFE34B4B;
        }
    }
    private GradientDrawable panel(boolean enabled) {
        GradientDrawable d=new GradientDrawable();
        d.setColor(prefs.getInt("theme",0)==1?0xFF161616:PANEL);
        d.setCornerRadius(dp(prefs.getInt("shape",1)==0?0:4));
        d.setStroke(dp(1),enabled?0xFF303030:0xFF222222);return d;
    }
    private TextView text(String s,int size,int colour,boolean bold) {
        TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(colour);
        t.setTypeface(Typeface.create("sans-serif",bold?Typeface.BOLD:Typeface.NORMAL));
        t.setGravity(Gravity.CENTER_VERTICAL);t.setIncludeFontPadding(false);return t;
    }
    private int dp(float x){return (int)(x*getResources().getDisplayMetrics().density+.5f);}
    private void info(String title,String message){new AlertDialog.Builder(this).setTitle(title).setMessage(message).setPositiveButton("OK",null).show();}
    private void openUrl(String url) {
        try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(url)));}
        catch(Exception e){Toast.makeText(this,"No browser available",Toast.LENGTH_SHORT).show();}
    }
    private void navigateBack() {
        if ("settings".equals(page) || "customize".equals(page) || "about".equals(page)) showPage("home");
        else if (!"home".equals(page)) showPage("settings");
        else super.onBackPressed();
    }
    @Override public void onBackPressed(){ navigateBack(); }
}
