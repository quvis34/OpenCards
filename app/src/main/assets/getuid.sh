#!/system/bin/sh
# SPDX-License-Identifier: AGPL-3.0-or-later
# Read LA_NFCID1 (param 0x33) from the controller via NCI + strace.
DEX="${NCI_DEX:-/data/adb/nci_tools/nci.dex}"
[ -f "$DEX" ] || DEX=/data/data/com.termux/files/home/nci_tools/nci.dex

find_hal_pid() {
    for n in android.hardware.nfc-service.sec \
             android.hardware.nfc-service \
             android.hardware.nfc@1.2-service \
             android.hardware.nfc@1.1-service \
             android.hardware.nfc@1.0-service \
             android.hardware.nfc@1.2-service-qti \
             nfc_hal vendor.nfc; do
        p=$(pidof "$n" 2>/dev/null | awk '{print $1}')
        [ -n "$p" ] && { echo "$p"; return 0; }
    done
    ps -A -o PID,NAME,ARGS 2>/dev/null \
        | grep -i nfc \
        | grep -v -E 'com.android.nfc|opencards|grep' \
        | awk 'NR==1{print $1}'
}

P=$(find_hal_pid)
if [ -z "$P" ]; then
    echo "ERR nfc_hal_not_running" >&2
    exit 1
fi

STRACE=$(command -v strace 2>/dev/null)
[ -n "$STRACE" ] || STRACE=/system/bin/strace
if [ ! -x "$STRACE" ]; then
    echo "ERR no_strace" >&2
    exit 1
fi

TR=/data/local/tmp/nci_uid_$$.tr
rm -f "$TR"
"$STRACE" -f -p "$P" -e trace=read,write -xx -s 300 -o "$TR" &
SPID=$!
sleep 1
CLASSPATH="$DEX" /system/bin/app_process /system/bin Nci 2003020133
sleep 1
kill "$SPID" 2>/dev/null
wait "$SPID" 2>/dev/null
grep -aE 'read\(6,|write\(6,' "$TR" | tail -4
rm -f "$TR"
