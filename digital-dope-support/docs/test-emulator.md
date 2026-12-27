# Blijvende Android-testemulator

AVD: `dda-compact-test`, ADB: `emulator-5560`.
De emulator draait zonder venster via `dda-test-emulator.service` onder gebruiker
`godlike`. De gebruikersservice is ingeschakeld; `loginctl enable-linger godlike`
zorgt ervoor dat hij ook zonder interactieve aanmelding bij het opstarten start.

De userdata van het AVD blijft op schijf. Er wordt niet gewist bij opnieuw starten.
Snapshots zijn uitgeschakeld; iedere start is een normale Android-boot. Een crash
wordt na 15 seconden herstart, maximaal vijf startpogingen per vijf minuten.

```sh
systemctl --user status dda-test-emulator.service
systemctl --user restart dda-test-emulator.service
journalctl --user -u dda-test-emulator.service -n 40
~/Android/Sdk/platform-tools/adb -s emulator-5560 shell getprop sys.boot_completed
```

Start dit AVD niet tegelijk handmatig: dezelfde userdata en poort zijn al bezet.
Andere emulators worden door deze service niet beheerd.
