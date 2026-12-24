#!/system/bin/sh
# MiSans VF for LineageOS 24 (Android 17) & APatch 0.14.0
SKIPUNZIP=0

ui_print "*****************************************"
ui_print "  MiSans VF (v4.009) for LineageOS 24"
ui_print "  Target: Android 17 / APatch 0.14.0"
ui_print "*****************************************"

# Display environment diagnostics
SDK=$(getprop ro.build.version.sdk)
REL=$(getprop ro.build.version.release)
LOS=$(getprop ro.lineage.version)
ui_print "- Android: ${REL:-unknown} (API ${SDK:-unknown})"
[ -n "$LOS" ] && ui_print "- LineageOS: $LOS"

if [ "$APATCH" = "true" ]; then
    ui_print "- Root: APatch ${APATCH_VER:-unknown} (${APATCH_VER_CODE:-unknown})"
elif [ "$KSU" = "true" ]; then
    ui_print "- Root: KernelSU ${KSU_VER:-unknown}"
else
    ui_print "- Root: Magisk ${MAGISK_VER:-unknown}"
fi

# Verify font binary exists
if [ ! -f "$MODPATH/system/fonts/MiSansVF.ttf" ]; then
    abort "! MiSansVF.ttf missing in module package!"
fi

# Patch stock system font XMLs dynamically
ui_print "- Patching system font XMLs..."
. "$MODPATH/patch_fonts.sh"
load_weight_config "$MODPATH"
ui_print "- Weight curve: Regular(400)=${W400}, Medium(500)=${W500}, Bold(700)=${W700}"

if [ -f /system/etc/font_fallback.xml ]; then
    ui_print "  - Found /system/etc/font_fallback.xml (Android 15+ engine)"
fi
if [ -f /system/etc/fonts.xml ]; then
    ui_print "  - Found /system/etc/fonts.xml (legacy compatibility)"
fi

if patch_all_font_xmls "$MODPATH"; then
    [ -f "$MODPATH/system/etc/font_fallback.xml" ] && ui_print "  - Patched font_fallback.xml successfully"
    [ -f "$MODPATH/system/etc/fonts.xml" ] && ui_print "  - Patched fonts.xml successfully"
else
    abort "! Failed to patch font XML files. Installation aborted to prevent bootloop."
fi

# Set permissions & SELinux contexts
set_perm_recursive "$MODPATH" 0 0 0755 0644
set_perm "$MODPATH/patch_fonts.sh" 0 0 0755
set_perm "$MODPATH/post-fs-data.sh" 0 0 0755
set_perm "$MODPATH/uninstall.sh" 0 0 0755
chcon -R u:object_r:system_file:s0 "$MODPATH/system" 2>/dev/null || true

# APatch 0.14.0 metamodule mount hint
if [ "$APATCH" = "true" ]; then
    if [ ! -d /data/adb/metamodule ] && [ ! -L /data/adb/metamodule ]; then
        ui_print "! Notice: APatch 0.14.0+ may require a mount metamodule"
        ui_print "  (e.g., meta-overlayfs or meta-hybrid_mount) if /system"
        ui_print "  overlays are not mounted automatically."
    fi
fi

ui_print "- Done! Please reboot to apply MiSans VF."
ui_print "- Tip: Ensure LineageOS Wallpaper & style font is set to Default."
