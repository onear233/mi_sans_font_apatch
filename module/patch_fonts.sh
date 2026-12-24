#!/system/bin/sh
# MiSans VF Dynamic Font XML Patcher for Android 15 / 16 / 17 (LineageOS 24)
# Supports both /system/etc/font_fallback.xml (primary) and /system/etc/fonts.xml (legacy)
# Safe, idempotent, preserves stock Roboto & NotoSansCJK as fallbacks.

MARKER="<!-- MiSans-VF-LOS24-Patched -->"

# Default fuller weight curve (MiSansVF wght range: 150..700)
W100=180
W200=230
W300=305
W400=380
W500=450
W600=540
W700=630
W800=670
W900=700

clamp_weight() {
    local v="$1"
    local def="$2"
    case "$v" in
        ''|*[!0-9]*) echo "$def"; return ;;
    esac
    if [ "$v" -lt 150 ]; then
        echo 150
    elif [ "$v" -gt 700 ]; then
        echo 700
    else
        echo "$v"
    fi
}

load_weight_config() {
    local moddir="$1"
    # Module default config, then optional persistent user override
    [ -f "$moddir/weight.conf" ] && . "$moddir/weight.conf"
    [ -f /data/adb/misans_weight.conf ] && . /data/adb/misans_weight.conf

    W100=$(clamp_weight "$W100" 180)
    W200=$(clamp_weight "$W200" 230)
    W300=$(clamp_weight "$W300" 305)
    W400=$(clamp_weight "$W400" 380)
    W500=$(clamp_weight "$W500" 450)
    W600=$(clamp_weight "$W600" 540)
    W700=$(clamp_weight "$W700" 630)
    W800=$(clamp_weight "$W800" 670)
    W900=$(clamp_weight "$W900" 700)
    WEIGHT_SIG="${W100}-${W200}-${W300}-${W400}-${W500}-${W600}-${W700}-${W800}-${W900}"
}

find_awk() {
    for bb in \
        /data/adb/ap/bin/busybox \
        /data/adb/ksu/bin/busybox \
        /data/adb/magisk/busybox \
        /system/bin/busybox \
        /system/xbin/busybox; do
        if [ -x "$bb" ] && "$bb" awk 'BEGIN { exit 0 }' 2>/dev/null; then
            echo "$bb awk"
            return 0
        fi
    done
    if command -v awk >/dev/null 2>&1; then
        echo "awk"
        return 0
    fi
    return 1
}

calc_hash() {
    local f="$1"
    if command -v sha256sum >/dev/null 2>&1; then
        sha256sum "$f" 2>/dev/null | cut -d' ' -f1
    elif [ -x /data/adb/ap/bin/busybox ]; then
        /data/adb/ap/bin/busybox sha256sum "$f" 2>/dev/null | cut -d' ' -f1
    elif command -v md5sum >/dev/null 2>&1; then
        md5sum "$f" 2>/dev/null | cut -d' ' -f1
    else
        wc -c < "$f" 2>/dev/null
    fi
}

validate_xml() {
    local xml="$1"
    [ -s "$xml" ] || return 1
    grep -q "<familyset" "$xml" || return 1
    grep -q "</familyset>" "$xml" || return 1
    grep -q "MiSansVF.ttf" "$xml" || return 1

    local awk_cmd
    awk_cmd=$(find_awk) || return 1
    # Verify balanced <family ...> and </family> tags
    $awk_cmd '
    {
        line = $0
        while (match(line, /<family([ \t>]|$)/)) {
            open_cnt++
            line = substr(line, RSTART + RLENGTH)
        }
        line = $0
        while (match(line, /<\/family>/)) {
            close_cnt++
            line = substr(line, RSTART + RLENGTH)
        }
    }
    END {
        if (open_cnt < 2 || open_cnt != close_cnt) exit 1
        exit 0
    }
    ' "$xml"
}

rewrite_existing_weights() {
    local src="$1"
    local dst="$2"
    local awk_cmd="$3"

    local dst_dir
    dst_dir=$(dirname "$dst")
    mkdir -p "$dst_dir"

    local tmp="${dst}.tmp.$$"
    rm -f "$tmp"

    $awk_cmd \
        -v w100="$W100" -v w200="$W200" -v w300="$W300" \
        -v w400="$W400" -v w500="$W500" -v w600="$W600" \
        -v w700="$W700" -v w800="$W800" -v w900="$W900" '
    BEGIN {
        map["100"] = w100; map["200"] = w200; map["300"] = w300
        map["400"] = w400; map["500"] = w500; map["600"] = w600
        map["700"] = w700; map["800"] = w800; map["900"] = w900
        pending_w = ""
    }
    {
        sub(/\r$/, "", $0)
        if ($0 ~ /<font[ \t]+weight="[0-9]+"[ \t]+style="normal">MiSansVF\.ttf/) {
            if (match($0, /weight="[0-9]+"/)) {
                w = substr($0, RSTART + 8, RLENGTH - 9)
                if (w in map) pending_w = w
            }
            print $0
            next
        }
        if (pending_w != "" && $0 ~ /<axis[ \t]+tag="wght"[ \t]+stylevalue="[0-9.]+"/) {
            line = $0
            sub(/stylevalue="[0-9.]+"/, "stylevalue=\"" map[pending_w] "\"", line)
            pending_w = ""
            print line
            next
        }
        if ($0 ~ /<\/font>/) {
            pending_w = ""
        }
        print $0
    }
    ' "$src" > "$tmp"

    if validate_xml "$tmp"; then
        mv -f "$tmp" "$dst"
        chmod 0644 "$dst"
        chown 0:0 "$dst" 2>/dev/null || true
        chcon u:object_r:system_file:s0 "$dst" 2>/dev/null || true
        return 0
    else
        rm -f "$tmp"
        return 1
    fi
}

patch_one_xml() {
    local src="$1"
    local dst="$2"
    local hash_file="$3"

    [ -f "$src" ] || return 0

    local awk_cmd
    awk_cmd=$(find_awk)
    if [ -z "$awk_cmd" ]; then
        return 1
    fi

    # Guard: if source is already patched (e.g. in-place module upgrade while mounted),
    # update MiSans weight axes in-place without double-patching or poisoning stock hash.
    if grep -q "$MARKER" "$src" 2>/dev/null; then
        rewrite_existing_weights "$src" "$dst" "$awk_cmd"
        return $?
    fi

    # Skip if both stock XML hash and weight config signature match cached state
    local src_hash=""
    src_hash=$(calc_hash "$src")
    local state_key="${src_hash}:${WEIGHT_SIG}"
    if [ -n "$hash_file" ] && [ -f "$hash_file" ] && [ -s "$dst" ]; then
        local old_key=""
        old_key=$(cat "$hash_file" 2>/dev/null)
        if [ -n "$src_hash" ] && [ "$state_key" = "$old_key" ]; then
            return 0
        fi
    fi

    local dst_dir
    dst_dir=$(dirname "$dst")
    mkdir -p "$dst_dir"

    local tmp="${dst}.tmp.$$"
    rm -f "$tmp"

    $awk_cmd \
        -v marker="$MARKER" \
        -v w100="$W100" -v w200="$W200" -v w300="$W300" \
        -v w400="$W400" -v w500="$W500" -v w600="$W600" \
        -v w700="$W700" -v w800="$W800" -v w900="$W900" '
    function print_misans_fonts() {
        print "        <font weight=\"100\" style=\"normal\">MiSansVF.ttf"
        print "            <axis tag=\"wght\" stylevalue=\"" w100 "\" />"
        print "        </font>"
        print "        <font weight=\"200\" style=\"normal\">MiSansVF.ttf"
        print "            <axis tag=\"wght\" stylevalue=\"" w200 "\" />"
        print "        </font>"
        print "        <font weight=\"300\" style=\"normal\">MiSansVF.ttf"
        print "            <axis tag=\"wght\" stylevalue=\"" w300 "\" />"
        print "        </font>"
        print "        <font weight=\"400\" style=\"normal\">MiSansVF.ttf"
        print "            <axis tag=\"wght\" stylevalue=\"" w400 "\" />"
        print "        </font>"
        print "        <font weight=\"500\" style=\"normal\">MiSansVF.ttf"
        print "            <axis tag=\"wght\" stylevalue=\"" w500 "\" />"
        print "        </font>"
        print "        <font weight=\"600\" style=\"normal\">MiSansVF.ttf"
        print "            <axis tag=\"wght\" stylevalue=\"" w600 "\" />"
        print "        </font>"
        print "        <font weight=\"700\" style=\"normal\">MiSansVF.ttf"
        print "            <axis tag=\"wght\" stylevalue=\"" w700 "\" />"
        print "        </font>"
        print "        <font weight=\"800\" style=\"normal\">MiSansVF.ttf"
        print "            <axis tag=\"wght\" stylevalue=\"" w800 "\" />"
        print "        </font>"
        print "        <font weight=\"900\" style=\"normal\">MiSansVF.ttf"
        print "            <axis tag=\"wght\" stylevalue=\"" w900 "\" />"
        print "        </font>"
    }

    function print_misans_family(attr) {
        print "    <family " attr ">"
        print_misans_fonts()
        print "    </family>"
    }

    BEGIN {
        in_skip = 0
        done_sans = 0
        done_cond = 0
        done_zh_hans = 0
        done_zh_hant = 0
        marker_printed = 0
    }

    {
        # Strip trailing CR if any
        sub(/\r$/, "", $0)

        # Insert marker right after <familyset ...>
        if (!marker_printed && $0 ~ /<familyset([ \t>]|$)/) {
            print $0
            print marker
            marker_printed = 1
            next
        }

        # Currently skipping lines inside replaced sans-serif-condensed block
        if (in_skip) {
            if ($0 ~ /<\/family>/) {
                in_skip = 0
            }
            next
        }

        # 1. Primary sans-serif family:
        #    Emit MiSansVF as named sans-serif, then keep stock Roboto block as unnamed fallback
        if (!done_sans && $0 ~ /<family[ \t][^>]*name="sans-serif"/) {
            done_sans = 1
            print_misans_family("name=\"sans-serif\"")
            # Convert original <family name="sans-serif" ...> into unnamed fallback family
            line = $0
            sub(/[ \t]+name="sans-serif"/, "", line)
            print line
            next
        }

        # 2. Condensed sans-serif family:
        #    Replace with MiSansVF (Roboto is already preserved as unnamed fallback above)
        if (!done_cond && $0 ~ /<family[ \t][^>]*name="sans-serif-condensed"/) {
            done_cond = 1
            print_misans_family("name=\"sans-serif-condensed\"")
            if ($0 !~ /<\/family>/) {
                in_skip = 1
            }
            next
        }

        # 3. Simplified Chinese fallback (zh-Hans):
        #    Prepend MiSansVF before the first stock zh-Hans family (keeping NotoSansCJK & NotoSerifCJK intact!)
        if (!done_zh_hans && $0 ~ /<family[ \t][^>]*lang="[^"]*zh-Hans[^"]*"/) {
            done_zh_hans = 1
            lang_attr = "lang=\"zh-Hans\""
            if (match($0, /lang="[^"]*"/)) {
                lang_attr = substr($0, RSTART, RLENGTH)
            }
            print_misans_family(lang_attr)
            print $0
            next
        }

        # 4. Traditional Chinese fallback (zh-Hant):
        #    Prepend MiSansVF before the first stock zh-Hant family (keeping NotoSansCJK TC intact!)
        if (!done_zh_hant && $0 ~ /<family[ \t][^>]*lang="[^"]*zh-Hant[^"]*"/) {
            done_zh_hant = 1
            lang_attr = "lang=\"zh-Hant\""
            if (match($0, /lang="[^"]*"/)) {
                lang_attr = substr($0, RSTART, RLENGTH)
            }
            print_misans_family(lang_attr)
            print $0
            next
        }

        print $0
    }
    ' "$src" > "$tmp"

    if validate_xml "$tmp"; then
        mv -f "$tmp" "$dst"
        chmod 0644 "$dst"
        chown 0:0 "$dst" 2>/dev/null || true
        chcon u:object_r:system_file:s0 "$dst" 2>/dev/null || true
        if [ -n "$hash_file" ] && [ -n "$src_hash" ]; then
            echo "$state_key" > "$hash_file"
        fi
        return 0
    else
        rm -f "$tmp"
        return 1
    fi
}

patch_all_font_xmls() {
    local moddir="$1"
    local etc_dir="$moddir/system/etc"
    local cache_dir="$moddir/.cache"
    mkdir -p "$etc_dir" "$cache_dir"
    chmod 0755 "$etc_dir"
    chown 0:0 "$etc_dir" 2>/dev/null || true
    chcon u:object_r:system_file:s0 "$etc_dir" 2>/dev/null || true

    load_weight_config "$moddir"

    local patched=0

    # Android 15 / 16 / 17 primary font configuration (LineageOS 24)
    if [ -f /system/etc/font_fallback.xml ]; then
        if patch_one_xml /system/etc/font_fallback.xml "$etc_dir/font_fallback.xml" "$cache_dir/font_fallback.hash"; then
            patched=$((patched + 1))
        fi
    fi

    # Legacy font configuration (read by some third-party apps / older NDK engines)
    if [ -f /system/etc/fonts.xml ]; then
        if patch_one_xml /system/etc/fonts.xml "$etc_dir/fonts.xml" "$cache_dir/fonts.hash"; then
            patched=$((patched + 1))
        fi
    fi

    [ "$patched" -gt 0 ]
}
