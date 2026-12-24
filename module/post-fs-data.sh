#!/system/bin/sh
# Runs before module overlay mounting on APatch / KernelSU / Magisk.
# Automatically re-patches font_fallback.xml / fonts.xml if LineageOS OTA updated stock XMLs.

MODDIR=${0%/*}

if [ -f "$MODDIR/patch_fonts.sh" ]; then
    . "$MODDIR/patch_fonts.sh"
    patch_all_font_xmls "$MODDIR"
fi
