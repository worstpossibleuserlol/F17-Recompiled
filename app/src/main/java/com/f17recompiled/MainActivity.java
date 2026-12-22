package com.f17recompiled;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.ClipboardManager;
import android.content.ClipData;
import android.content.pm.ActivityInfo;
import android.database.Cursor;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.content.res.ColorStateList;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.InputDevice;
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
    private static final int BG = 0xFF12191E, PANEL = 0xFF202A30, WHITE = 0xFFF8F6EE, MUTED = 0xFFAAB4BA;
    private static final int FIFA_YELLOW = 0xFFFFD42A;
    private static final String VERSION = "1.0.3-alpha";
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
    private static final int PICK_ISO = 1, PICK_MODS = 2, PICK_PROFILE = 3, PICK_DRIVER_PACKAGE = 4;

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
        autoLaunchPending = prefs.getInt("startup", 1) == 1
                && prefs.getBoolean("last_session_started", false)
                && isoUri != null && isoAccessValid;
        if (autoLaunchPending && isoRegion == RuntimeBridge.Region.FIFA17) {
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
        TextView menuButton = text("MENU  ›", 10, accent(), true);
        menuButton.setPadding(dp(12), dp(8), dp(12), dp(8));
        menuButton.setBackground(panel(true));
        menuButton.setOnClickListener(v -> showPage("menu"));
        header.addView(menuButton);
        shell.addView(header);
        View line = new View(this); line.setBackgroundColor(accent());
        shell.addView(line, new LinearLayout.LayoutParams(-1, dp(2)));
        host = new FrameLayout(this);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, 0, 1);
        lp.topMargin = dp(8); shell.addView(host, lp);
        TextView footer = text("F17 RECOMPILED  /  " + VERSION.toUpperCase(Locale.ROOT) + "  /  XBOX 360 ARM64", 9, MUTED, true);
        footer.setGravity(Gravity.CENTER);
        footer.setLetterSpacing(.08f);
        footer.setPadding(0, dp(7), 0, dp(1));
        shell.addView(footer, new LinearLayout.LayoutParams(-1, dp(20)));
        setContentView(shell);
    }
    private void showPage(String name) {
        page = name;
        View v;
        switch (name) {
            case "menu": v = menu(); break;
            case "profiles": v = profiles(); break;
            case "library": v = library(); break;
            case "launch": v = launchPreflight(); break;
            case "save_data": v = saveData(); break;
            case "shader_cache": v = shaderCache(); break;
            case "updates": v = updates(); break;
            case "accessibility": v = accessibility(); break;
            case "help": v = help(); break;
            case "settings": v = settings(); break;
            case "graphics": v = graphics(); break;
            case "scaling": v = scaling(); break;
            case "framegen": v = frameGeneration(); break;
            case "drivers": v = drivers(); break;
            case "session": v = session(); break;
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
        v.animate().alpha(1f).translationY(0f).setDuration(prefs.getBoolean("motion", true) ? 185 : 0).start();
    }

    private View home() {
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(7), dp(6), dp(7), dp(14));
        FrameLayout hero = new FrameLayout(this);
        hero.setBackground(panel(true)); hero.setClipToOutline(true);
        ImageView backdrop = new ImageView(this); backdrop.setImageResource(R.drawable.f17_pitch_banner);
        backdrop.setScaleType(ImageView.ScaleType.CENTER_CROP);
        hero.addView(backdrop, new FrameLayout.LayoutParams(-1, -1));
        View shade = new View(this); shade.setBackgroundColor(0x550A1115);
        hero.addView(shade, new FrameLayout.LayoutParams(-1, -1));
        LinearLayout copy = new LinearLayout(this); copy.setOrientation(LinearLayout.VERTICAL);
        copy.setGravity(Gravity.CENTER_VERTICAL); copy.setPadding(dp(17), dp(12), dp(118), dp(12));
        hero.addView(copy, new FrameLayout.LayoutParams(-1, -1, Gravity.START));
        TextView kicker = text("EA SPORTS  /  XBOX 360", 9, FIFA_YELLOW, true);
        kicker.setLetterSpacing(.13f); copy.addView(kicker);
        TextView title = text("FIFA 17", 31, WHITE, true); title.setLetterSpacing(.025f);
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(-1, -2);
        titleLp.topMargin = dp(4); copy.addView(title, titleLp);
        TextView edition = text("RECOMPILED FOR ANDROID", 9, 0xFFE4E9E8, true);
        edition.setLetterSpacing(.11f);
        LinearLayout.LayoutParams editionLp = new LinearLayout.LayoutParams(-1, -2);
        editionLp.topMargin = dp(3); copy.addView(edition, editionLp);
        ImageView cover = new ImageView(this); cover.setImageResource(R.mipmap.ic_launcher);
        cover.setScaleType(ImageView.ScaleType.FIT_CENTER);
        FrameLayout.LayoutParams coverLp = new FrameLayout.LayoutParams(dp(106), dp(106), Gravity.END | Gravity.CENTER_VERTICAL);
        coverLp.rightMargin = dp(12); hero.addView(cover, coverLp);
        LinearLayout.LayoutParams heroLp = new LinearLayout.LayoutParams(-1, dp(146));
        heroLp.bottomMargin = dp(10); content.addView(hero, heroLp);

        TextView status = text(isoStatus() + "   ·   " + (RuntimeBridge.isReady(this)
                ? "RUNTIME DETECTED" : "RUNTIME CHECK REQUIRED"), 9, accent(), true);
        status.setPadding(dp(5), dp(4), dp(5), dp(9)); status.setLetterSpacing(.045f);
        content.addView(status);
        section(content, "QUICK ACCESS");
        boolean ready = isoUri != null && isoAccessValid && isoRegion == RuntimeBridge.Region.FIFA17
                && RuntimeBridge.isReady(this);
        action(content, "LAUNCH FIFA 17", ready ? "Start the verified Xbox 360 game session" : launchBlockedReason(),
                ready, this::launchGame);
        action(content, isoUri == null ? "IMPORT GAME IMAGE" : "CHANGE GAME IMAGE",
                isoUri == null ? "Select a FIFA 17 Xbox 360 ISO from any region" : "Saved image: " + isoName + " · replace only when needed", true, this::pickIso);
        action(content, "GAME LIBRARY", "View imported game and verification status", true, () -> showPage("library"));
        action(content, "DRIVER MANAGER", DriverStore.summary(this), true, () -> showPage("drivers"));
        action(content, "STARTUP & SESSION", "Resume behaviour and safe return-to-menu options", true, () -> showPage("session"));
        action(content, "ALL MENUS", "Browse controls, graphics, saves, diagnostics and more", true, () -> showPage("menu"));
        action(content, "SETTINGS", "Configure supported runtime and interface options", true, () -> showPage("settings"));
        section(content, "PROJECT");
        action(content, "ABOUT & CREDITS", "Version, GitHub sources and third-party notices", true, () -> showPage("about"));
        return scroll(content);
    }


    private void action(LinearLayout parent, String title, String detail, boolean enabled, Runnable click) {
        LinearLayout item = new LinearLayout(this); item.setGravity(Gravity.CENTER_VERTICAL);
        item.setPadding(dp(12), dp(10), dp(12), dp(10)); item.setMinimumHeight(dp(64));
        item.setBackground(ripple(panel(enabled)));
        LinearLayout.LayoutParams itemLp = new LinearLayout.LayoutParams(-1, -2);
        itemLp.bottomMargin = dp(7); parent.addView(item, itemLp);
        View stripe = new View(this); stripe.setBackgroundColor(enabled ? accent() : 0xFF687078);
        item.addView(stripe, new LinearLayout.LayoutParams(dp(3), dp(38)));
        int iconResource = title.contains("CONTROLLER") ? R.drawable.ic_menu_gamepad
                : title.contains("IMAGE") || title.contains("LIBRARY") ? R.drawable.ic_menu_folder
                : title.contains("SETTINGS") || title.contains("MENUS") ? R.drawable.ic_menu_settings
                : R.drawable.ic_menu_display;
        ImageView icon = new ImageView(this); icon.setImageResource(iconResource);
        icon.setColorFilter(enabled ? accent() : MUTED);
        LinearLayout.LayoutParams iconLp = new LinearLayout.LayoutParams(dp(23), dp(23));
        iconLp.leftMargin = dp(11); iconLp.rightMargin = dp(10); item.addView(icon, iconLp);
        LinearLayout labels = new LinearLayout(this); labels.setOrientation(LinearLayout.VERTICAL);
        item.addView(labels, new LinearLayout.LayoutParams(0, -2, 1));
        labels.addView(text(title, 12, enabled ? WHITE : MUTED, true));
        TextView sub = text(detail, 9, MUTED, false); sub.setMaxLines(2);
        LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(-1, -2);
        subLp.topMargin = dp(3); labels.addView(sub, subLp);
        item.addView(text(enabled ? "›" : "—", 21, enabled ? accent() : MUTED, false));
        item.setFocusable(enabled);
        if (enabled) item.setOnClickListener(v -> {
            if (prefs.getBoolean("haptics", true)) v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
            click.run();
        }); else item.setEnabled(false);
    }

    private View settings() {
        LinearLayout l = page("SETTINGS", "Runtime and device configuration.");
        row(l,"DISPLAY & GRAPHICS","Internal resolution and native game output",()->showPage("graphics"));
        row(l,"LOSSLESS-STYLE SCALING","FidelityFX FSR upscaling and CAS sharpening",()->showPage("scaling"));
        row(l,"FRAME GENERATION","Unavailable in the current Android runtime",()->showPage("framegen"));
        row(l,"DRIVERS","System Vulkan, Turnip eligibility and imported driver packages",()->showPage("drivers"));
        row(l,"STARTUP & SESSION","Automatic resume, saved ISO access and return-to-menu behaviour",()->showPage("session"));
        row(l,"PERFORMANCE PROFILES","Resolution and FSR/CAS presets",()->showPage("profiles"));
        row(l,"PERFORMANCE","Connected runtime status and cache limits",()->showPage("performance"));
        row(l,"CONTROLS","Gamepad, touchscreen and vibration",()->showPage("controls"));
        row(l,"AUDIO","Output mode, latency and volume",()->showPage("audio"));
        row(l,"STORAGE","ISO access, imported files and cache",()->showPage("storage"));
        row(l,"MODS","Import and organize Xbox 360 mod files",()->showPage("mods"));
        row(l,"DIAGNOSTICS","Device checks and exportable support report",()->showPage("diagnostics"));
        row(l,"GAME LIBRARY","Imported ISO and verification status",()->showPage("library"));
        row(l,"LAUNCH & COMPATIBILITY","Preflight checks before starting FIFA 17",()->showPage("launch"));
        row(l,"SAVE DATA & STATES","Current support and limitations",()->showPage("save_data"));
        row(l,"SHADER CACHE","Runtime cache status and limitations",()->showPage("shader_cache"));
        row(l,"UPDATES","Version information and project releases",()->showPage("updates"));
        row(l,"ACCESSIBILITY","Text size and motion preferences",()->showPage("accessibility"));
        row(l,"HELP & TROUBLESHOOTING","Import, launch and controller guidance",()->showPage("help"));
        row(l,"ABOUT","Project, runtime and licenses",()->showPage("about"));
        return scroll(l);
    }
    private View menu() {
        LinearLayout l=page("ALL MENUS","Browse every F17 section. About is kept at the bottom.");
        section(l,"GAME");
        row(l,"GAME LIBRARY","Imported ISO and file verification",()->showPage("library"));
        row(l,"LAUNCH & COMPATIBILITY","Runtime checks and launch readiness",()->showPage("launch"));
        row(l,"IMPORT GAME","Choose a FIFA 17 Xbox 360 USA ISO",this::pickIso);
        section(l,"CONFIGURATION");
        row(l,"CONTROLLER & INPUT","Touch layout and connected gamepads",()->showPage("controls"));
        row(l,"DISPLAY & GRAPHICS","Resolution, FPS cap and VSync",()->showPage("graphics"));
        row(l,"SCALING","FSR and CAS output filters",()->showPage("scaling"));
        row(l,"FRAME GENERATION","Runtime support status",()->showPage("framegen"));
        row(l,"PERFORMANCE PROFILES","Presets for supported resolution and output scaling",()->showPage("profiles"));
        row(l,"PERFORMANCE","Runtime-aware performance and cache status",()->showPage("performance"));
        row(l,"AUDIO","Audio integration status",()->showPage("audio"));
        row(l,"DRIVERS","System Vulkan, Turnip eligibility and imported driver packages",()->showPage("drivers"));
        section(l,"SESSION & RECOVERY");
        row(l,"STARTUP & SESSION","Resume last game or open the F17 start menu",()->showPage("session"));
        row(l,"STORAGE","ISO permission and temporary cache",()->showPage("storage"));
        row(l,"MOD LIBRARY","Imported mod files (mounting not implemented)",()->showPage("mods"));
        row(l,"SAVE DATA & STATES","Save-state support status",()->showPage("save_data"));
        row(l,"SHADER CACHE","Runtime cache status",()->showPage("shader_cache"));
        section(l,"APP");
        row(l,"CUSTOMIZE","Black/yellow theme, text and layout",()->showPage("customize"));
        row(l,"ACCESSIBILITY","Text size and reduced motion",()->showPage("accessibility"));
        row(l,"DIAGNOSTICS","Device checks and support report",()->showPage("diagnostics"));
        row(l,"UPDATES","Current version and GitHub releases",()->showPage("updates"));
        row(l,"HELP","Setup and troubleshooting",()->showPage("help"));
        row(l,"ABOUT","Version, runtime and third-party notices",()->showPage("about"));
        return scroll(l);
    }

    private View library() {
        LinearLayout l=page("GAME LIBRARY","F17 currently manages one verified game document.");
        section(l,"IMPORTED GAME");
        row(l,"FIFA 17 · XBOX 360",isoUri==null?"No game imported":isoName,()->info("Game file",isoStatus()));
        row(l,"FILE STATUS",isoStatus(),()->showPage("launch"));
        row(l,"IMPORT / REPLACE ISO","Select an Xbox 360 .iso from Android storage",this::pickIso);
        row(l,"RECHECK GAME METADATA","Re-scan title ID and region",()->{
            if(isoUri==null) info("No game imported","Import the FIFA 17 ISO first.");
            else verifyIsoAsync(isoUri,true);
        });
        row(l,"STORAGE DETAILS","Manage permissions and forget the selected ISO",()->showPage("storage"));
        note(l,"The original ISO is opened read-only. F17 does not copy, modify, patch or redistribute the game image.");
        return scroll(l);
    }

    private View launchPreflight() {
        LinearLayout l=page("LAUNCH & COMPATIBILITY","All checks must pass before Launch is enabled.");
        row(l,"GAME ID / REGION",isoStatus(),()->showPage("library"));
        row(l,"DOCUMENT ACCESS",isoAccessValid?"Persistent read permission available":"Not available · re-import the ISO",()->showPage("storage"));
        row(l,"ARM64 + VULKAN RUNTIME",RuntimeBridge.isReady(this)?"Libraries and Vulkan requirements detected":"Unavailable · see Diagnostics",()->showPage("diagnostics"));
        row(l,"GAME BOOT TEST","Not yet verified on a physical Android device",()->info("Gameplay validation","A successful APK build does not prove that FIFA 17 boots or runs correctly. Device testing is still required."));
        row(l,"LAUNCH FIFA 17",launchBlockedReason(),()->launchGame());
        note(l,"The metadata check verifies the declared FIFA 17 title ID and region. It does not prove that an ISO dump is complete or authentic.");
        return scroll(l);
    }

    private View saveData() {
        LinearLayout l=page("SAVE DATA & STATES","Support status for game progress and emulator snapshots.");
        row(l,"IN-GAME SAVE DATA","Handled by the emulated game/runtime when supported",()->{});
        row(l,"SAVE STATES","Not exposed by the current Xenia Android integration",()->info("Save states unavailable","F17 does not currently provide save-state creation, restore, slots or rewind. The feature must be implemented and tested in the native runtime before it can be enabled."));
        row(l,"BACKUP / RESTORE","No F17 backup manager is available yet",()->{});
        note(l,"Do not assume that a save-state feature exists. Back up game data only through a documented Xenia-supported method once available.");
        return scroll(l);
    }

    private View shaderCache() {
        LinearLayout l=page("SHADER CACHE","Status of Xenia's internal shader compilation and cache.");
        row(l,"RUNTIME SHADER PIPELINE","Managed internally by the Xenia runtime",()->{});
        row(l,"CACHE CONTROLS","No cache clear/export controls are exposed by this Android bridge",()->{});
        row(l,"ASYNC COMPILATION","Not configurable through the current F17 bridge",()->{});
        note(l,"F17 does not show a fake shader-cache toggle. Cache management will be added only when the native runtime exposes a safe, verified API.");
        return scroll(l);
    }

    private View updates() {
        LinearLayout l=page("UPDATES","Release information for this alpha build.");
        row(l,"INSTALLED VERSION",VERSION,()->{});
        row(l,"RELEASE CHANNEL","Alpha · ARM64 debug build",()->{});
        row(l,"CHECK RELEASES","Open the project's GitHub Releases page",()->openUrl(REPO+"/releases"));
        row(l,"SOURCE CODE","Review commits, issues and build status",()->openUrl(REPO));
        note(l,"F17 does not yet include an in-app updater. Installing a newer APK is a manual action.");
        return scroll(l);
    }

    private View accessibility() {
        LinearLayout l=page("ACCESSIBILITY","Display and motion settings for the F17 interface.");
        toggle(l,"LARGER INTERFACE TEXT","large_text",false);
        toggle(l,"REDUCE MENU MOTION","motion",true);
        choice(l,"LAYOUT DENSITY","density",new String[]{"Comfortable","Compact"},0);
        note(l,"These options affect the F17 menus. They do not change the game's internal rendering or controller hitboxes.");
        return scroll(l);
    }

    private View help() {
        LinearLayout l=page("HELP & TROUBLESHOOTING","Quick setup notes for the alpha release.");
        row(l,"1 · IMPORT THE GAME","Choose your legally obtained FIFA 17 Xbox 360 USA .iso",this::pickIso);
        row(l,"2 · WAIT FOR VERIFICATION","The title ID and region must pass before Launch is enabled",()->showPage("library"));
        row(l,"3 · START THE RUNTIME","A compatible ARM64 device and Vulkan driver are required",()->showPage("launch"));
        row(l,"4 · CONTROLLER CUSTOMIZATION","Open the in-game Guide menu, choose Customize, drag controls, then Done",()->showPage("controls"));
        row(l,"BUILD / DEVICE REPORT","Copy diagnostic details for troubleshooting",this::copyDiagnostics);
        note(l,"Known alpha limits: FIFA 17 gameplay is unverified; frame generation and save states are unavailable; imported mods are not mounted; audio and driver tuning are not exposed.");
        return scroll(l);
    }



    private View graphics() {
        LinearLayout l=page("DISPLAY & GRAPHICS","Rendering and frame pacing settings passed to Xenia at launch.");
        section(l,"RENDERING");
        choice(l,"INTERNAL RESOLUTION","internal_resolution",
                new String[]{"640 × 480","800 × 600","1024 × 768","1280 × 720",
                        "1360 × 768","1440 × 900","1680 × 1050","1920 × 1080"},3);
        row(l,"UPSCALE & SHARPEN","FidelityFX FSR and CAS output filters",()->showPage("scaling"));
        row(l,"PERFORMANCE PROFILES","Use a preset for supported resolution and scaling settings",()->showPage("profiles"));
        section(l,"FRAME PACING");
        choice(l,"FPS LIMIT","fps",new String[]{"30 FPS","60 FPS"},0);
        toggle(l,"V-SYNC","vsync",true);
        note(l,"Resolution, the 30/60 FPS selection and VSync are passed into Xenia's configuration bundle. Aspect-ratio overrides are not exposed because the current bridge does not map them.");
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
        LinearLayout l=page("DRIVER MANAGER","Manage driver packages and readable names without touching Android system files.");
        section(l,"ACTIVE RENDERER");
        row(l,"SYSTEM VULKAN DRIVER","Active · supplied by Android / device manufacturer",
                () -> info("System Vulkan driver","F17 currently uses the Vulkan driver selected by Android. This is the only driver that the current runtime can safely use."));
        row(l,"VULKAN CAPABILITY",vulkan(),()->info("Vulkan",vulkan()));
        section(l,"PREFERRED PROFILE");
        String selected=DriverStore.getSelected(this);
        row(l,"SYSTEM · DEFAULT",selected.equals("system")?"Selected":"Select Android's installed driver",
                ()->selectDriverProfile("system"));
        row(l,"TURNIP · ADRENO ONLY",!DriverStore.isAdrenoDevice()?"Unavailable on this GPU family":(selected.equals("turnip")?"Selected · profile only":"Select profile (runtime loader unavailable)"),
                ()->{
                    if(!DriverStore.isAdrenoDevice()) {
                        info("Turnip unavailable","Turnip is designed for Qualcomm Adreno GPUs. This device reports a non-Adreno GPU, so the System driver remains the supported choice.");
                    } else selectDriverProfile("turnip");
                });
        section(l,"CUSTOM DRIVER PACKAGES");
        row(l,"IMPORT DRIVER PACKAGE","ZIP / APK bundle containing Vulkan .so files, or an ARM64 .so",this::pickDriverPackage);
        row(l,"IMPORT JSON PROFILE","Store a legacy configuration profile for reference",this::pickProfile);
        File[] packages=DriverStore.list(this);
        if(packages.length==0) note(l,"No custom driver packages imported.");
        for(File pkg:packages) {
            final File item=pkg;
            row(l,DriverStore.getDisplayName(this,item.getName()),
                    item.getName()+" · "+DriverStore.formatSize(item.length())+(selected.equals("custom:"+item.getName())?" · preferred":""),
                    ()->driverPackageActions(item));
        }
        row(l,"RESET PREFERRED DRIVER","Return to Android's System Vulkan driver",()->selectDriverProfile("system"));
        note(l,"Important: imported packages are safely stored and can be renamed, but this alpha does not load or replace Vulkan .so files. Android keeps control of the active driver. Turnip and custom package selection are saved profile metadata only until a validated runtime loader exists; no root access or system-file changes are attempted.");
        return scroll(l);
    }

    private void selectDriverProfile(String id) {
        if("turnip".equals(id) && !DriverStore.isAdrenoDevice()) {
            info("Turnip unavailable","Turnip supports Qualcomm Adreno GPUs, not Mali GPUs.");return;
        }
        if(id.startsWith("custom:")) {
            String fileName=id.substring("custom:".length());
            if(!new File(DriverStore.directory(this),fileName).isFile()) {
                info("Driver package missing","The selected package is no longer in the private driver library.");
                DriverStore.setSelected(this,"system");showPage("drivers");return;
            }
        }
        DriverStore.setSelected(this,id);
        Toast.makeText(this,"Preferred profile saved · active renderer remains System Vulkan",Toast.LENGTH_LONG).show();
        showPage("drivers");
    }

    private void driverPackageActions(File item) {
        String[] options={"RENAME DISPLAY NAME","SET AS PREFERRED PROFILE","DELETE PACKAGE"};
        new AlertDialog.Builder(this).setTitle(DriverStore.getDisplayName(this,item.getName()))
                .setItems(options,(dialog,which)->{
                    if(which==0) {
                        android.widget.EditText input=new android.widget.EditText(this);
                        input.setSingleLine(true);input.setText(DriverStore.getDisplayName(this,item.getName()));
                        input.setSelection(input.getText().length());input.setHint("Example: MaliSX2");
                        new AlertDialog.Builder(this).setTitle("DRIVER DISPLAY NAME").setView(input)
                                .setNegativeButton("CANCEL",null)
                                .setPositiveButton("SAVE",(d,w)->{
                                    try { DriverStore.setDisplayName(this,item.getName(),input.getText().toString());showPage("drivers"); }
                                    catch(IllegalArgumentException invalid) { info("Invalid display name",invalid.getMessage()); }
                                }).show();
                    } else if(which==1) selectDriverProfile("custom:"+item.getName());
                    else if(which==2) {
                        new AlertDialog.Builder(this).setTitle("DELETE DRIVER PACKAGE?")
                                .setMessage("Delete the private imported copy? The original file on your device is untouched.")
                                .setNegativeButton("CANCEL",null)
                                .setPositiveButton("DELETE",(d,w)->{DriverStore.delete(this,item);showPage("drivers");}).show();
                    }
                }).setNegativeButton("CLOSE",null).show();
    }

    private View session() {
        LinearLayout l=page("STARTUP & SESSION","Control what happens when F17 is opened again.");
        choice(l,"STARTUP BEHAVIOUR","startup",new String[]{"Open start menu","Resume last game"},1);
        row(l,"LAST SESSION",prefs.getBoolean("last_session_started",false)?"Resume marker saved":"No game session waiting to resume",
                ()->info("Session status",prefs.getBoolean("last_session_started",false)
                        ?"F17 will reopen the saved FIFA 17 session when Resume last game is selected. Press Android Back during gameplay to open the session menu and choose RETURN TO F17 MENU."
                        :"The next app launch opens the start menu."));
        row(l,"SAVED GAME IMAGE",isoUri==null?"No imported ISO":isoName+" · "+(isoAccessValid?"permission retained":"permission needs repair"),
                ()->showPage("library"));
        row(l,"OPEN START MENU NEXT TIME","Disable automatic resume without removing the ISO",()->{
            prefs.edit().putBoolean("last_session_started",false).apply();
            Toast.makeText(this,"Start menu will open next time · ISO remains saved",Toast.LENGTH_LONG).show();
            showPage("session");
        });
        note(l,"While a game is running, press Android Back to open the session menu. Choose RETURN TO F17 MENU to end only the game session; the imported ISO and its saved Android permission remain intact. Choose EXIT F17 APP to close the app while preserving automatic resume for the next launch.");
        return scroll(l);
    }

    private View profiles() {
        LinearLayout l=page("PERFORMANCE PROFILES","Presets only change settings the native bridge actually consumes.");
        section(l,"QUICK PRESETS");
        row(l,"PERFORMANCE","1024 × 768 · FSR balanced · lower internal resolution",()->applyProfile("PERFORMANCE",2,1,1,1));
        row(l,"BALANCED","1280 × 720 · FSR balanced · general starting point",()->applyProfile("BALANCED",3,1,1,2));
        row(l,"QUALITY","1440 × 900 · FSR output · higher internal resolution",()->applyProfile("QUALITY",5,1,2,2));
        row(l,"NATIVE 720P","1280 × 720 · spatial scaler disabled",()->applyProfile("NATIVE 720P",3,0,1,0));
        row(l,"CURRENT SETTINGS",profileName(),()->info("Current profile",profileName()+"\nThese settings apply the next time FIFA 17 is launched."));
        note(l,"Profiles do not overclock the phone, unlock a frame rate, promise a performance result or enable frame generation. Device performance and thermal behaviour still require gameplay testing.");
        return scroll(l);
    }
    private void applyProfile(String name,int resolution,int scaler,int fsr,int cas) {
        prefs.edit().putInt("internal_resolution",resolution).putInt("output_scaler",scaler)
                .putInt("fsr_sharpness",fsr).putInt("cas_sharpness",cas).apply();
        Toast.makeText(this,name+" preset saved · applies next launch",Toast.LENGTH_SHORT).show();
        showPage("profiles");
    }
    private String profileName() {
        int r=prefs.getInt("internal_resolution",3),sc=prefs.getInt("output_scaler",1);
        int f=prefs.getInt("fsr_sharpness",1),c=prefs.getInt("cas_sharpness",2);
        if(r==2&&sc==1&&f==1&&c==1)return "PERFORMANCE";
        if(r==3&&sc==1&&f==1&&c==2)return "BALANCED";
        if(r==5&&sc==1&&f==2&&c==2)return "QUALITY";
        if(r==3&&sc==0&&c==0)return "NATIVE 720P";
        return "CUSTOM";
    }

    private View performance() {
        LinearLayout l=page("PERFORMANCE","Runtime-aware launch profiles and device behaviour.");
        row(l,"PERFORMANCE PROFILES",profileName(),()->showPage("profiles"));
        toggle(l,"KEEP SCREEN AWAKE","keep_awake",true);
        row(l,"SHADER CACHE","Read-only status and current runtime limitations",()->showPage("shader_cache"));
        row(l,"DIAGNOSTICS","Device, Vulkan, runtime and controller information",()->showPage("diagnostics"));
        note(l,"Keep Screen Awake is applied as an Android window flag. CPU worker count, live FPS/frametime overlay and shader-cache tuning are not exposed as active runtime controls.");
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
        LinearLayout l=page("AUDIO","Audio controls are not exposed by the current native bridge.");
        row(l,"AUDIO OUTPUT","Xenia runtime default · not configurable here",()->{});
        row(l,"LATENCY CONTROL","Not exposed by the current Android integration",()->{});
        row(l,"MIXER / VOLUME","Use Android system volume controls",()->{});
        note(l,"F17 will not show non-functional audio switches. Per-game audio routing and latency settings require a verified native runtime API.");
        return scroll(l);
    }
    private View storage() {
        LinearLayout l=page("STORAGE","The ISO stays where it is. F17 keeps its document access grant.");
        row(l,"CURRENT ISO",isoUri==null?"None imported":isoName+" · "+isoFileSize()+" · "+(readable(isoUri)?"accessible":"access lost"),
                ()->info("ISO",isoStatus()+"\nSize: "+isoFileSize()+"\nLast verification: "+isoVerificationTime()));
        row(l,"CHANGE ISO","Choose another FIFA 17 Xbox 360 image",this::pickIso);
        row(l,"RE-VERIFY CURRENT IMAGE",isoUri==null?"Import an image first":"Repeat the FIFA 17 title-ID check",()->{
            if(isoUri==null) info("No image imported","Choose a FIFA 17 image first.");
            else verifyIsoAsync(isoUri,true);
        });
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
        row(l,"ISO",isoStatus()+" · "+isoFileSize(),()->info("ISO details",isoStatus()+"\nFile: "+(isoName==null?"None":isoName)+"\nSize: "+isoFileSize()+"\nLast verification: "+isoVerificationTime()));
        row(l,"CONNECTED GAMEPADS",connectedGamepads(),()->info("Connected gamepads",connectedGamepads()));
        row(l,"COPY DIAGNOSTIC REPORT","Copy device and runtime information",this::copyDiagnostics);
        row(l,"SHARE DIAGNOSTIC REPORT","Send the report through an Android share target",this::shareDiagnostics);
        return scroll(l);
    }

    private View customize() {
        LinearLayout l=page("CUSTOMIZE","FIFA-inspired graphite, pitch green and signature yellow.");
        choice(l,"SURFACE","theme",new String[]{"FIFA Graphite","Pitch Green"},0);
        choice(l,"ACCENT COLOUR","accent",new String[]{"White","F17 Yellow","Amber"},1);
        choice(l,"LAYOUT DENSITY","density",new String[]{"Comfortable","Compact"},0);
        choice(l,"BUTTON SHAPE","shape",new String[]{"Square","Soft rounded"},1);
        toggle(l,"MENU ANIMATIONS","motion",true);
        toggle(l,"LARGER INTERFACE TEXT","large_text",false);
        toggle(l,"HAPTIC FEEDBACK","haptics",true);
        choice(l,"STARTUP BEHAVIOUR","startup",new String[]{"Open menu","Resume last game"},1);
        row(l,"RESTORE DEFAULTS","Reset settings; keep ISO and imported mods",this::restoreDefaults);
        return scroll(l);
    }

    private View about() {
        LinearLayout l=page("ABOUT","An independent Android project.");
        row(l,"APP NAME","F17 Recompiled",()->{});
        row(l,"VERSION",VERSION+" · Android ARM64 target",()->{});
        row(l,"GITHUB REPOSITORY","worstpossibleuserlol/F17-Recompiled",()->openUrl(REPO));
        row(l,"RUNTIME RESEARCH","Xeo / Xenia Canary · third-party project",()->openUrl("https://github.com/chuckstation/xeo"));
        note(l,"F17 Recompiled is not affiliated with or endorsed by EA, Microsoft or Xbox. FIFA and Xbox trademarks belong to their respective owners. Use legally obtained game files and mods you have permission to use.");
        return scroll(l);
    }

    private LinearLayout page(String title,String subtitle) {
        LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);l.setPadding(dp(8),dp(7),dp(8),dp(5));
        LinearLayout heading=new LinearLayout(this);heading.setGravity(Gravity.CENTER_VERTICAL);
        TextView h=text(title,17,WHITE,true);h.setLetterSpacing(.035f);
        heading.addView(h,new LinearLayout.LayoutParams(0,-2,1));
        if(!"home".equals(page)){
            TextView back=text("‹  BACK",10,accent(),true);back.setPadding(dp(12),dp(8),dp(12),dp(8));
            back.setBackground(ripple(panel(true)));back.setOnClickListener(v->{
                if(prefs.getBoolean("haptics",true))v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                navigateBack();
            });heading.addView(back);
        }
        l.addView(heading);TextView sub=text(subtitle,9,MUTED,false);
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.topMargin=dp(5);p.bottomMargin=dp(10);l.addView(sub,p);
        return l;
    }


    private View scroll(LinearLayout content) {
        ScrollView v=new ScrollView(this);v.setFillViewport(true);v.setClipToPadding(false);
        v.setSmoothScrollingEnabled(true);v.setVerticalScrollBarEnabled(true);v.setScrollbarFadingEnabled(true);
        v.setScrollBarStyle(View.SCROLLBARS_INSIDE_OVERLAY);v.setOverScrollMode(View.OVER_SCROLL_IF_CONTENT_SCROLLS);
        v.setBackgroundColor(BG);v.addView(content,new ScrollView.LayoutParams(-1,-2));return v;
    }


    private void row(LinearLayout parent,String title,String detail,Runnable click) {
        LinearLayout r=new LinearLayout(this);r.setOrientation(LinearLayout.VERTICAL);
        r.setPadding(dp(12),dp(prefs.getInt("density",0)==1?7:10),dp(12),dp(10));r.setMinimumHeight(dp(52));
        r.setBackground(ripple(panel(true)));
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.bottomMargin=dp(6);parent.addView(r,p);
        LinearLayout header=new LinearLayout(this);header.setGravity(Gravity.CENTER_VERTICAL);
        header.addView(text(title,11,WHITE,true),new LinearLayout.LayoutParams(0,-2,1));
        header.addView(text("›",18,accent(),false));r.addView(header);
        TextView d=text(detail,9,MUTED,false);d.setMaxLines(2);
        LinearLayout.LayoutParams dp=new LinearLayout.LayoutParams(-1,-2);dp.topMargin=dp(3);r.addView(d,dp);
        r.setFocusable(true);r.setOnClickListener(v->{
            if(prefs.getBoolean("haptics",true))v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
            click.run();
        });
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
    private void pickDriverPackage() {
        Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("*/*");i.putExtra(Intent.EXTRA_MIME_TYPES,new String[]{"application/zip","application/vnd.android.package-archive","application/octet-stream"});
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);startActivityForResult(i,PICK_DRIVER_PACKAGE);
    }
    private void importDriverPackage(Uri uri) {
        final String sourceName=displayName(uri);
        Toast.makeText(this,"Importing driver package…",Toast.LENGTH_SHORT).show();
        modExecutor.execute(() -> {
            String importedName=null;
            String failure=null;
            try {
                importedName=DriverStore.importPackage(getApplicationContext(),uri,sourceName);
            } catch(Exception error) {
                failure=error.getMessage()==null?"The selected package could not be validated.":error.getMessage();
            }
            final String completed=importedName;
            final String errorText=failure;
            runOnUiThread(() -> {
                if(isFinishing()||isDestroyed())return;
                if(completed!=null) {
                    info("Driver package imported",DriverStore.getDisplayName(this,completed)
                            +" was copied into F17 private storage. You can rename its display label "
                            +"or mark it as a preferred profile. The active Vulkan driver remains "
                            +"System until runtime driver loading is implemented.");
                } else {
                    info("Driver import failed",errorText==null
                            ?"The selected package could not be validated.":errorText);
                }
                showPage("drivers");
            });
        });
    }
    @Override protected void onActivityResult(int request,int result,Intent data) {
        super.onActivityResult(request,result,data);
        if(result!=RESULT_OK||data==null){if(request==PICK_ISO)showPage("home");return;}
        if(request==PICK_ISO&&data.getData()!=null) importIso(data.getData(),data.getFlags());
        else if(request==PICK_MODS) importMods(data);
        else if(request==PICK_PROFILE&&data.getData()!=null) importProfile(data.getData());
        else if(request==PICK_DRIVER_PACKAGE&&data.getData()!=null) importDriverPackage(data.getData());
    }
    private void importIso(Uri uri,int flags) {
        String name=displayName(uri);
        if(!IsoRegionVerifier.isSupportedImageName(name)) {
            info("Wrong file type","Select a FIFA 17 Xbox 360 .iso or .xiso image. The menu remains open.");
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
                .putBoolean("last_session_started",false).putLong("iso_verified_at_ms",0L).apply();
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
                prefs.edit().putLong("iso_verified_at_ms",
                        result==RuntimeBridge.Region.FIFA17?System.currentTimeMillis():0L).apply();
                if("home".equals(page))showPage("home");
                if (autoLaunchPending) {
                    autoLaunchPending = false;
                    if (result == RuntimeBridge.Region.FIFA17) {
                        launchGame();
                    } else {
                        prefs.edit().putBoolean("last_session_started", false).apply();
                        info("Automatic launch stopped",
                                "The saved image is no longer verified as FIFA 17. "
                                        + "Check the ISO from the main menu.");
                    }
                }
                if(showResult) {
                    if(result==RuntimeBridge.Region.FIFA17)
                        info("ISO verified",isoName+"\nFIFA 17 XEX metadata verified (all regions accepted).");
                    else if(result==RuntimeBridge.Region.OTHER)
                        info("FIFA 17 not recognized","The image does not contain the FIFA 17 Xbox 360 title ID.");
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
        prefs.edit().remove("iso_uri").remove("iso_name").remove("iso_verified_at_ms").putBoolean("last_session_started",false).apply();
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
            info("No ISO imported","Choose the FIFA 17 Xbox 360 image first.");
            return;
        }
        if(!isoAccessValid || !readable(isoUri)) {
            isoAccessValid=false;
            showPage("home");
            info("ISO access lost","F17 kept the saved file reference, but Android could not open it. Re-import the document to restore access.");
            return;
        }
        if(isoRegion!=RuntimeBridge.Region.FIFA17) {
            if(!isoCheckRunning)verifyIsoAsync(isoUri,true);
            info("ISO verification pending","F17 must verify the FIFA 17 image before launching.");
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
        if(isoUri==null) return "Import the FIFA 17 ISO first";
        if(!isoAccessValid) return "ISO access lost · re-import the document";
        RuntimeBridge.Region region=isoRegion;
        if(region==RuntimeBridge.Region.OTHER) return "Not recognized as FIFA 17 · title ID mismatch";
        if(region!=RuntimeBridge.Region.FIFA17) return "region not verified";
        if(!RuntimeBridge.isReady(this)) return RuntimeBridge.unavailableReason(this);
        return "Ready";
    }

    private String isoStatus() {
        if(isoUri==null)return "NO ISO IMPORTED";
        if(!isoAccessValid)return "ACCESS LOST · RE-IMPORT";
        RuntimeBridge.Region r=isoRegion;
        if(r==RuntimeBridge.Region.FIFA17)return "FIFA 17 VERIFIED · ALL REGIONS";
        if(r==RuntimeBridge.Region.OTHER)return "NOT RECOGNIZED AS FIFA 17";
        return "IMPORTED · FIFA 17 CHECK PENDING";
    }

    private String isoFileSize() {
        if(isoUri==null)return "Unknown size";
        try(Cursor cursor=getContentResolver().query(
                isoUri,new String[]{OpenableColumns.SIZE},null,null,null)) {
            if(cursor!=null && cursor.moveToFirst()) {
                int column=cursor.getColumnIndex(OpenableColumns.SIZE);
                if(column>=0 && !cursor.isNull(column)) {
                    long bytes=cursor.getLong(column);
                    if(bytes>=0)return String.format(Locale.US,"%.2f GB",bytes/1073741824.0);
                }
            }
        } catch(Exception ignored) {
            // Some document providers do not expose a size column.
        }
        return "Size unavailable";
    }

    private String isoVerificationTime() {
        long verified=prefs.getLong("iso_verified_at_ms",0L);
        if(verified<=0L)return "Not verified";
        return new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss",Locale.US)
                .format(new java.util.Date(verified));
    }

    private String vulkan() {
        for(android.content.pm.FeatureInfo f:getPackageManager().getSystemAvailableFeatures())
            if("android.hardware.vulkan.version".equals(f.name))return String.format(Locale.US,"Vulkan · 0x%08X",f.version);
        return "Vulkan version not reported by Android";
    }
    private String connectedGamepads() {
        ArrayList<String> devices = new ArrayList<>();
        for (int id : InputDevice.getDeviceIds()) {
            InputDevice device = InputDevice.getDevice(id);
            if (device == null) continue;
            int sources = device.getSources();
            boolean gamepad = (sources & InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD
                    || (sources & InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK;
            if (gamepad) devices.add(device.getName());
        }
        if (devices.isEmpty()) return "No external gamepad detected";
        StringBuilder result = new StringBuilder();
        for (int i = 0; i < devices.size(); i++) {
            if (i > 0) result.append(", ");
            result.append(devices.get(i));
        }
        return result.toString();
    }
    private String diagnosticReport() {
        String abi = Build.SUPPORTED_ABIS.length == 0 ? "Unknown" : Build.SUPPORTED_ABIS[0];
        return "F17 Recompiled "+VERSION+"\nDevice: "+Build.MANUFACTURER+" "+Build.MODEL
                +"\nAndroid: "+Build.VERSION.RELEASE+" (API "+Build.VERSION.SDK_INT+")"
                +"\nABI: "+abi+"\nVulkan: "+vulkan()+"\nRuntime: "+RuntimeBridge.unavailableReason(this)
                +"\nISO: "+isoStatus()+"\nISO file: "+(isoName==null?"None":isoName)+"\nISO size: "+isoFileSize()+"\nLast verification: "+isoVerificationTime()+"\nGamepads: "+connectedGamepads()
                +"\nGameplay validation: not verified on a physical device.";
    }
    private void copyDiagnostics() {
        ClipboardManager clipboard = (ClipboardManager)getSystemService(CLIPBOARD_SERVICE);
        if (clipboard == null) { info("Diagnostics unavailable","Android clipboard service is not available."); return; }
        clipboard.setPrimaryClip(ClipData.newPlainText("F17 diagnostic report", diagnosticReport()));
        Toast.makeText(this,"Diagnostic report copied",Toast.LENGTH_SHORT).show();
    }

    private void shareDiagnostics() {
        Intent send=new Intent(Intent.ACTION_SEND);
        send.setType("text/plain");
        send.putExtra(Intent.EXTRA_SUBJECT,"F17 Recompiled diagnostic report");
        send.putExtra(Intent.EXTRA_TEXT,diagnosticReport());
        startActivity(Intent.createChooser(send,"Share F17 diagnostics"));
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
        switch(prefs.getInt("accent",1)){case 0:return 0xFFF1F2EC;case 2:return 0xFFFFAC36;default:return FIFA_YELLOW;}
    }
    private GradientDrawable panel(boolean enabled) {
        GradientDrawable d=new GradientDrawable();
        d.setColor(prefs.getInt("theme",0)==1?0xFF1C3029:PANEL);
        d.setCornerRadius(dp(prefs.getInt("shape",1)==0?3:9));
        d.setStroke(dp(1),enabled?0xFF3A474D:0xFF2C373D);return d;
    }
    private RippleDrawable ripple(GradientDrawable background) {
        return new RippleDrawable(ColorStateList.valueOf(0x55FFD42A),background,null);
    }

    private TextView text(String s,int size,int colour,boolean bold) {
        TextView t=new TextView(this);t.setText(s);t.setTextSize(size*(prefs!=null && prefs.getBoolean("large_text",false)?1.12f:1.0f));t.setTextColor(colour);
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
        if ("home".equals(page)) {
            super.onBackPressed();
            return;
        }
        if ("menu".equals(page) || "settings".equals(page)
                || "customize".equals(page) || "about".equals(page)) {
            showPage("home");
        } else {
            showPage("menu");
        }
    }
    @Override public void onBackPressed(){ navigateBack(); }
}
