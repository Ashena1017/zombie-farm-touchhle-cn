package org.touchhle.android;

import android.app.Instrumentation;
import android.os.Bundle;
import android.app.Activity;
import android.content.ContextWrapper;
import android.content.pm.ApplicationInfo;
import org.json.JSONObject;
import java.io.*;
import java.nio.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.*;

/** Runs against isolated cache fixtures, never the player's sandbox or settings. */
public class ManagerTestRunner extends Instrumentation {
    private int checks;
    private final StringBuilder report = new StringBuilder();
    @Override public void onCreate(Bundle args) { super.onCreate(args); start(); }
    private void check(boolean value, String name) {
        if (!value) throw new AssertionError(name);
        checks++; report.append("PASS ").append(name).append('\n');
    }
    private interface Attempt { void run() throws Exception; }
    private ZfStorage fixtureApk(File apk, File root) throws IOException {
        ContextWrapper context = new ContextWrapper(getTargetContext()) {
            @Override public ApplicationInfo getApplicationInfo() {
                ApplicationInfo info = new ApplicationInfo(super.getApplicationInfo());
                info.sourceDir = apk.getPath();
                return info;
            }
        };
        return new ZfStorage(context, root, new File(root, "test.lock"));
    }
    private void reject(Attempt action, String name) throws Exception {
        boolean rejected = false;
        try { action.run(); } catch (Exception e) { rejected = true; }
        check(rejected, name);
    }
    private void checkFarmAlbum(File root) throws Exception {
        android.content.Context app = getTargetContext();
        File photo = new File(root, "ZombieFarm-test-" + UUID.randomUUID() + ".png");
        ZfStorage.atomic(photo, new byte[]{0, 1, 2});
        reject(() -> FarmAlbum.publish(app, photo), "invalid farm image cannot be published");
        check(photo.isFile(), "failed album export retains its source");
        if (android.os.Build.VERSION.SDK_INT < 29
                && app.checkCallingOrSelfPermission(android.Manifest.permission.WRITE_EXTERNAL_STORAGE)
                   != android.content.pm.PackageManager.PERMISSION_GRANTED) return;
        android.graphics.Bitmap bitmap = android.graphics.Bitmap.createBitmap(2, 1, android.graphics.Bitmap.Config.ARGB_8888);
        bitmap.setPixel(0, 0, 0xff00ff00);
        bitmap.setPixel(1, 0, 0xffff0000);
        ByteArrayOutputStream encoded = new ByteArrayOutputStream();
        check(bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, encoded), "create photo fixture");
        bitmap.recycle();
        byte[] png = encoded.toByteArray();
        android.content.SharedPreferences receipts = app.getSharedPreferences("farm_photo_exports", 0);
        Set<android.net.Uri> created = new HashSet<>();
        try {
            ZfStorage.atomic(photo, png);
            android.net.Uri published = FarmAlbum.publish(app, photo);
            created.add(published);
            check(!photo.exists(), "gallery export consumes completed PNG");
            try (InputStream in = app.getContentResolver().openInputStream(published)) {
                check(in != null && Arrays.equals(png, ZfIpa.readLimited(in, 4096)), "gallery preserves game PNG bytes");
            }
            if (android.os.Build.VERSION.SDK_INT >= 29) {
                try (android.database.Cursor row = app.getContentResolver().query(published,
                        new String[]{"relative_path", "is_pending"}, null, null, null)) {
                    check(row != null && row.moveToFirst() && "Pictures/ZombieFarm/".equals(row.getString(0))
                            && row.getInt(1) == 0, "picture is visible in the ZombieFarm album");
                }
            }
            // Simulate process exit after publishing the row but before unlinking the source.
            ZfStorage.atomic(photo, png);
            check(receipts.edit().putString(photo.getName(), published.toString()).commit(), "record interrupted export");
            android.net.Uri retried = FarmAlbum.publish(app, photo);
            created.add(retried);
            check(published.equals(retried) && !photo.exists(), "retry uses existing gallery image");
        } finally {
            receipts.edit().remove(photo.getName()).commit();
            for (android.net.Uri row : created) app.getContentResolver().delete(row, null, null);
        }
    }
    private static byte[] fixture() {
        byte[] b = new byte[512]; ByteBuffer v = ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN); v.putInt(0, 14);
        byte[] marker = {1,9,0,0,0,0x55,0x4e,0x44,0x45,0x46,0x49,0x4e,0x45,0x44};
        System.arraycopy(marker, 0, b, 30, marker.length); v.putInt(30 + 0x42, 4); v.putInt(30 + 0x46, 200);
        v.position(30 + 0x56);
        v.putInt(1).putInt(2); // one completed quest
        v.putInt(2).putInt(46).putInt(3).putInt(1).putInt(0).putInt(1).putInt(47).putInt(0);
        return b;
    }
    private static byte[] backupZip(String id, String entry, byte[] data) throws Exception {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(bytes)) {
            zip.putNextEntry(new ZipEntry("zf_backup.json"));
            zip.write(new JSONObject().put("format", 1).put("appId", id).put("offset", 0).toString().getBytes(StandardCharsets.UTF_8));
            zip.closeEntry(); zip.putNextEntry(new ZipEntry(entry)); zip.write(data); zip.closeEntry();
        }
        return bytes.toByteArray();
    }
    private void checkDocumentTree(File testRoot) throws Exception {
        File external = new File(testRoot, "provider");
        if (!external.mkdir()) throw new IOException("Cannot create document provider fixture");
        ContextWrapper context = new ContextWrapper(getTargetContext()) {
            @Override public File getExternalFilesDir(String type) { return external; }
        };
        android.content.pm.ProviderInfo info = new android.content.pm.ProviderInfo();
        info.authority = context.getPackageName() + ".provider";
        info.exported = info.grantUriPermissions = true;
        info.readPermission = info.writePermission = android.Manifest.permission.MANAGE_DOCUMENTS;
        DocumentsProvider provider = new DocumentsProvider();
        provider.attachInfo(context, info);

        String label = context.getApplicationInfo().loadLabel(context.getPackageManager()).toString();
        String title = android.provider.DocumentsContract.Root.COLUMN_TITLE;
        try (android.database.Cursor roots = provider.queryRoots(new String[]{title})) {
            check(label.contains("测试版") && roots.moveToFirst() && label.equals(roots.getString(0)),
                "test edition is identified on the launcher and in the system file picker");
        }
        String directory = android.provider.DocumentsContract.Document.MIME_TYPE_DIR;
        String farm = provider.createDocument("root/", directory, "farm");
        String other = provider.createDocument("root/", directory, "farm-backup");
        String item = provider.createDocument(farm, "text/plain", "crop.txt");
        check(provider.isChildDocument(farm, item) && provider.isChildDocument("root/", item),
            "file picker recognizes direct and nested children");
        check(!provider.isChildDocument(farm, other), "file picker separates similarly named sibling directories");
        String moved = provider.moveDocument(item, farm, other);
        String renamed = provider.renameDocument(moved, "seed.txt");
        check(provider.isChildDocument(other, renamed) && !provider.isChildDocument(farm, renamed)
            && new File(external, "farm-backup/seed.txt").isFile(), "file picker tracks moved and renamed documents");
    }
    private static Set<File> recoveryCopies(File manual) throws IOException {
        File dir = new File(manual.getParentFile(), "recovery");
        if (!dir.exists()) return new HashSet<>();
        File[] copies = dir.listFiles((parent, name) -> name.endsWith(".zip"));
        if (copies == null) throw new IOException("Cannot list recovery copies");
        return new HashSet<>(Arrays.asList(copies));
    }
    private void checkDamagedFarmRecovery(ZfStorage store, String id, File manual) throws Exception {
        byte[] good = fixture();
        File prefs = new File(store.sandbox(id), "Library/Preferences/game.plist");
        for (boolean fromZip : new boolean[]{true, false}) {
            byte[] old = fromZip ? new byte[0] : Arrays.copyOf(good, 30 + 0x5e);
            ZfStorage.atomic(store.live(id), old);
            ZfStorage.atomic(prefs, new byte[]{42});
            List<File> before = store.backups(id);
            Set<File> earlier = recoveryCopies(manual);
            reject(() -> store.backup(id, "manual"), "damaged farm cannot create a manual backup, ZIP restore=" + fromZip);
            check(before.equals(store.backups(id)), "failed manual backup leaves the list untouched, ZIP restore=" + fromZip);
            if (fromZip) {
                try (InputStream in = new FileInputStream(manual)) { store.restore(id, in); }
            } else {
                store.importSave(id, new ByteArrayInputStream(good));
            }
            byte[] expectedPrefs = fromZip ? "original preferences".getBytes(StandardCharsets.UTF_8) : new byte[]{42};
            check(Arrays.equals(good, ZfStorage.bytes(store.live(id))) && Arrays.equals(expectedPrefs, ZfStorage.bytes(prefs))
                && before.equals(store.backups(id)), "good farm replaces damaged save, ZIP restore=" + fromZip);
            Set<File> copies = recoveryCopies(manual);
            copies.removeAll(earlier);
            check(copies.size() == 1, "damaged original kept separately, ZIP restore=" + fromZip);
            try (ZipFile zip = new ZipFile(copies.iterator().next());
                 InputStream save = zip.getInputStream(zip.getEntry("sandbox/Documents/saveGame.bin2"));
                 InputStream preferences = zip.getInputStream(zip.getEntry("sandbox/Library/Preferences/game.plist"))) {
                check(Arrays.equals(old, ZfIpa.readLimited(save, 1024)) && Arrays.equals(new byte[]{42}, ZfIpa.readLimited(preferences, 1024)),
                    "recovery copy preserves the exact damaged save and preferences, ZIP restore=" + fromZip);
            }
        }
        JSONObject settings = store.settings(id);
        long previous = settings.optLong("offset", 0);
        store.settings(id, settings.put("offset", Long.MAX_VALUE));
        try {
            reject(() -> store.backup(id, "manual"), "manual backup rejects a clock the game could never restore");
        } finally {
            store.settings(id, settings.put("offset", previous));
        }
    }
    private void checkNewFarm(ZfStorage store, String id) throws Exception {
        File profile = new File(store.sandbox(id), "Documents/profile.txt");
        File other = store.live("com.playforge.ZombieFarmChinese");
        ZfStorage.atomic(other, new byte[]{9, 8});
        byte[] farm = ZfStorage.bytes(store.live(id)), player = ZfStorage.bytes(profile);
        long offset = store.settings(id).getLong("offset");
        List<File> existing = store.backups(id);
        File resetCopy = store.resetFarm(id);
        check(!store.hasFarmData(id) && !store.sandbox(id).exists() && store.backups(id).contains(resetCopy)
            && store.backups(id).containsAll(existing), "new farm removes the live sandbox and retains all backups");
        check(store.settings(id).getLong("offset") == offset && Arrays.equals(ZfStorage.bytes(other), new byte[]{9, 8}),
            "new farm preserves clock and other games");
        reject(() -> store.resetFarm(id), "repeat reset with no current farm refused");
        ZfStorage.atomic(store.live(id), fixture());
        try (InputStream in = new FileInputStream(resetCopy)) { store.restore(id, in); }
        check(Arrays.equals(farm, ZfStorage.bytes(store.live(id))) && Arrays.equals(player, ZfStorage.bytes(profile)),
            "pre-reset backup restores the exact farm and profile over a new save");
        // A failed backup must never detach the current farm.
        try (RandomAccessFile large = new RandomAccessFile(store.live(id), "rw")) {
            large.setLength(17 * 1024 * 1024);
            reject(() -> store.resetFarm(id), "backup size failure aborts new farm");
            check(store.live(id).length() == large.length() && Arrays.equals(player, ZfStorage.bytes(profile)),
                "failed reset preserves live data");
        }
        for (boolean missing : new boolean[]{false, true}) {
            ZfStorage.atomic(profile, player);
            if (missing) check(!store.live(id).exists(), "missing-main fixture");
            else ZfStorage.atomic(store.live(id), new byte[]{14});
            check(store.hasFarmData(id), "partial farm is visible, missing main=" + missing);
            File damaged = store.resetFarm(id);
            try (ZipFile archive = new ZipFile(damaged);
                 InputStream in = archive.getInputStream(archive.getEntry("sandbox/Documents/profile.txt"))) {
                check(!store.hasFarmData(id) && damaged.getParentFile().getName().equals("recovery")
                    && Arrays.equals(ZfIpa.readLimited(in, 1024), player)
                    && (archive.getEntry("sandbox/Documents/saveGame.bin2") == null) == missing,
                    "new farm keeps damaged data in a recovery copy, missing main=" + missing);
            }
        }
    }
    private void checkAppearance() {
        android.content.SharedPreferences prefs = getTargetContext().getSharedPreferences("appearance_test", 0);
        prefs.edit().clear().commit();
        try {
            ZfAppearance style = new ZfAppearance(prefs);
            check(style.mode.equals(ZfAppearance.ASTRA) && style.accent() == ZfAppearance.COLORS[ZfAppearance.MINT]
                    && style.dark(true) && style.dark(false), "new manager defaults to Astra in both system modes");
            for (boolean oldDark : new boolean[]{true, false}) {
                prefs.edit().putBoolean("night_mode", oldDark).apply();
                style = new ZfAppearance(prefs);
                check(style.dark(!oldDark) == oldDark, "legacy explicit night_mode " + oldDark + " survives upgrade");
            }
            style.choice = ZfAppearance.CUSTOM; style.custom = 0xff00ffaa; style.save();
            style = new ZfAppearance(prefs);
            check(!prefs.contains("night_mode") && !style.dark(true) && style.accent() == 0xff00ffaa,
                "explicit theme and custom color round trip");
            style.choice = 2; style.save(); style = new ZfAppearance(prefs);
            check(style.accent() == ZfAppearance.COLORS[2] && style.custom == 0xff00ffaa,
                "choosing a preset keeps the last custom color");
            style.reset(); style = new ZfAppearance(prefs);
            check(style.mode.equals(ZfAppearance.ASTRA) && style.choice == ZfAppearance.MINT
                    && style.custom == ZfAppearance.COLORS[ZfAppearance.MINT], "reset restores Astra and mint");
            for (boolean dark : new boolean[]{true, false}) {
                for (int color : new int[]{0xff000000, 0xffffffff, 0xff808080, 0xffb57b98}) {
                    ZfAppearance.Palette p = new ZfAppearance.Palette(color, dark);
                    check(ZfAppearance.contrast(p.accent, p.onAccent) >= 4.5
                        && ZfAppearance.contrast(p.accentText, p.soft) >= 4.5
                        && ZfAppearance.contrast(p.accentText, p.background) >= 4.5
                        && ZfAppearance.contrast(p.accentText, p.surface) >= 4.5,
                        "readable buttons and text with accent " + Integer.toHexString(color) + " in dark=" + dark);
                }
            }
        } finally {
            prefs.edit().clear().commit();
        }
    }
    @Override public void onStart() {
        Bundle result = new Bundle(); File root = new File(getTargetContext().getCacheDir(), "zf-manager-tests-" + UUID.randomUUID());
        try {
            checkAppearance();
            String cert = ManagerActivity.signatureOfSelf(getTargetContext());
            String expected = ManagerActivity.expectedCertificate(getTargetContext().getPackageName());
            check(expected.equals(ManagerActivity.PROJECT_TEST_CERT), "QA expects its own project certificate");
            check(!ManagerActivity.OFFICIAL_CERT.equalsIgnoreCase(cert), "QA is signed separately from the player build");
            check(ManagerActivity.expectedCertificate("org.touchhle.zombiefarm").equals(ManagerActivity.OFFICIAL_CERT)
                && !expected.equals(ManagerActivity.OFFICIAL_CERT), "player edition only trusts its release certificate");
            if (!root.mkdirs()) throw new IOException("Cannot create test directory");
            checkDocumentTree(root);
            checkFarmAlbum(root);
            ZfStorage store = new ZfStorage(getTargetContext(), root, new File(root, "test.lock"));
            try (ZfStorage.Lease held = store.lock()) {
                check(store.gameRunning(), "exclusive lock blocks a second operation");
                check(store.ensureBundled() == null, "clean install extracts the fixed-name IPA without warning");
                ZfIpa ipa = store.selected(); String id = ipa.appId;
                check(id.equals("com.playforge.ZombieFarm.ZFR"), "bundled binary plist and executable");
                File xmlIpa = new File(root, "xml-fixture.zip");
                try (ZipOutputStream zip = new ZipOutputStream(new FileOutputStream(xmlIpa))) {
                    zip.putNextEntry(new ZipEntry("Payload/ZFR.app/Info.plist"));
                    zip.write(("<?xml version=\"1.0\"?><!DOCTYPE plist PUBLIC \"-//Apple//DTD PLIST 1.0//EN\" \"http://www.apple.com/DTDs/PropertyList-1.0.dtd\">"
                        + "<plist><dict><key>CFBundleIdentifier</key><string>com.playforge.ZombieFarm.ZFR</string>"
                        + "<key>CFBundleExecutable</key><string>ZFR</string><key>CFBundleVersion</key><string>1.0</string></dict></plist>")
                        .getBytes(StandardCharsets.UTF_8)); zip.closeEntry();
                    zip.putNextEntry(new ZipEntry("Payload/ZFR.app/ZFR")); zip.write(new byte[]{1}); zip.closeEntry();
                }
                check(ZfIpa.read(xmlIpa).version.equals("1.0"), "XML IPA plist with external DTD");
                String bundledHash = BuildConfig.BUNDLED_IPA_SHA256;
                check(ZfStorage.hash(ipa.file).equals(bundledHash), "bundled IPA bytes unchanged");
                ZfIpa custom;
                try (InputStream in = new FileInputStream(xmlIpa)) { custom = store.importIpa(in, "custom.ipa"); }
                check(store.ensureBundled() == null && store.selected().file.equals(custom.file),
                    "extra selected IPA does not affect the bundled audit");
                try (RandomAccessFile altered = new RandomAccessFile(ipa.file, "rw")) {
                    int value = altered.read(); altered.seek(0); altered.write(value ^ 1);
                }
                ZfStorage.atomic(new File(store.apps, ZfStorage.BUNDLED + ".sha256"),
                    ZfStorage.hash(ipa.file).getBytes(StandardCharsets.US_ASCII));
                check(store.ensureBundled().contains("替换") && ZfStorage.hash(ipa.file).equals(bundledHash),
                    "same-size replacement with a matching external stamp is reported and repaired");
                check(new File(store.apps, ZfStorage.BUNDLED + ".sha256").delete() && ipa.file.delete()
                    && store.ensureBundled().contains("缺少") && ZfStorage.hash(ipa.file).equals(bundledHash)
                    && store.selected().file.equals(custom.file), "missing built-in is reported, restored, and preserves the selected custom IPA");
                // The existing ZIP fixture has no assets/<bundled name> entry.
                ZfStorage absentAsset = fixtureApk(xmlIpa, root);
                check(absentAsset.ensureBundled().contains("APK") && absentAsset.selected().file.equals(custom.file),
                    "missing APK asset is detected even with a healthy extracted IPA and a custom selection");
                File repack = new File(root, "repack.apk");
                try (ZipOutputStream zip = new ZipOutputStream(new FileOutputStream(repack))) {
                    zip.putNextEntry(new ZipEntry("assets/" + ZfStorage.BUNDLED)); zip.write(42); zip.closeEntry();
                }
                ZfStorage alteredAsset = fixtureApk(repack, root);
                check(alteredAsset.ensureBundled().contains("不一致") && ZfStorage.hash(ipa.file).equals(bundledHash),
                    "repacked asset bytes are checked against the embedded pin, preserving the installed game");
                check(ipa.file.delete() && absentAsset.ensureBundled().contains("APK")
                    && absentAsset.selected().file.equals(custom.file), "missing APK asset and installed IPA still allow imported games");
                check(alteredAsset.ensureBundled().contains("不一致") && !ipa.file.exists(), "a bad APK cannot install a fake built-in IPA");
                check(store.ensureBundled().contains("缺少"), "official APK recovers the test deletion");
                File receipt = new File(root, "zf_bundled_ipa.receipt");
                String oldInstall = ZfStorage.hash(custom.file) + "\n" + custom.file.getName() + "\nold.apk\n1";
                ZfStorage.atomic(receipt, oldInstall.getBytes(StandardCharsets.UTF_8));
                check(ipa.file.delete() && store.ensureBundled() == null && store.selected().file.equals(ipa.file)
                    && custom.file.exists(), "renamed official upgrade migrates an authenticated prior selection without warning");
                ZfStorage.atomic(receipt, oldInstall.replace(ZfStorage.hash(custom.file), bundledHash).getBytes(StandardCharsets.UTF_8));
                store.select(custom);
                check(store.ensureBundled() == null && store.selected().file.equals(custom.file),
                    "modified old version remains selected and available during upgrade");
                reject(() -> store.deleteIpa(ZfStorage.BUNDLED), "backend protects the bundled game");
                reject(() -> store.deleteIpa("../" + xmlIpa.getName()), "only listed IPA filenames can be removed");
                store.deleteIpa(custom.file.getName());
                check(!custom.file.exists() && xmlIpa.exists() && store.selected().file.equals(ipa.file),
                    "deleting the selected import falls back to the bundled game and preserves original source");
                File legacy = new File(store.apps, "Zombie_Farm_v29fix.ipa");
                try (InputStream in = new FileInputStream(xmlIpa); OutputStream out = new FileOutputStream(legacy)) {
                    ZfStorage.copy(in, out, 65536);
                }
                store.deleteIpa(legacy.getName());
                check(!legacy.exists() && ZfStorage.hash(ipa.file).equals(bundledHash)
                    && store.selected().file.equals(ipa.file), "deleting an unselected legacy IPA preserves current selection and bundled bytes");
                JSONObject app = new JSONObject().put("family", "ipad").put("scale", "3/2").put("fps", "120").put("fix", false);
                store.settings(id, app);
                JSONObject roundtrip = store.settings(id);
                check(roundtrip.getString("family").equals("ipad") && roundtrip.getString("scale").equals("3/2")
                    && roundtrip.getString("fps").equals("120") && !roundtrip.getBoolean("fix"), "settings round trip");
                check(store.advance(id, 3600) == 3600 && store.advance(id, 0) == 3600 && store.advance(id, 60) == 3660, "cumulative clock and normal launch");
                check(store.settings("com.playforge.ZombieFarmChinese").optLong("offset", 0) == 0, "per-game clock isolation");
                reject(() -> store.advance(id, Long.MAX_VALUE), "clock overflow refused");
                reject(() -> store.settings(id, new JSONObject().put("scale", "1/0")), "invalid scale refused");
                check(ZfStorage.scale("1.5") == ZfStorage.scale("3/2"), "fraction and decimal scale equivalent");
                check(ZfStorage.scale("6") == 6 && ZfStorage.scale("4.5") == ZfStorage.scale("9/2"), "scale through six and high fraction accepted");
                reject(() -> ZfStorage.scale("6.01"), "scale above six refused");
                check(ZfStorage.scale("4.294967295") > 4 && ZfStorage.scale("1.0000000000") == 1,
                    "large decimal components that reduce into the emulator range are accepted");
                reject(() -> ZfStorage.scale("4.294967297"), "scale with out-of-range reduced numerator refused");
                reject(() -> ZfStorage.scale("1.0000000001"), "scale with out-of-range reduced denominator refused");
                check(ZfStorage.validScaleOrDefault("4.294967297").equals(ZfStorage.DEFAULT_SCALE),
                    "legacy invalid scale falls back to the default at launch");
                byte[] original = fixture(); ZfStorage.atomic(store.live(id), original);
                File profile = new File(store.sandbox(id), "Documents/profile.txt");
                ZfStorage.atomic(profile, "original profile".getBytes(StandardCharsets.UTF_8));
                File preferences = new File(store.sandbox(id), "Library/Preferences/game.plist");
                ZfStorage.atomic(preferences, "original preferences".getBytes(StandardCharsets.UTF_8));
                File manual = store.backup(id, "manual");
                File[] largeFiles = {new File(store.sandbox(id), "Documents/a"), new File(store.sandbox(id), "Documents/b")};
                for (File file : largeFiles) {
                    try (RandomAccessFile large = new RandomAccessFile(file, "rw")) {
                        large.setLength(65L * 1024 * 1024);
                    }
                }
                try {
                    reject(() -> store.backup(id, "oversized"), "backup rejects combined data exceeding the restore limit");
                    check(store.backups(id).size() == 1, "failed backup does not replace existing backups or publish a partial one");
                } finally {
                    for (File file : largeFiles) if (!file.delete()) throw new IOException("Cannot delete test fixture " + file);
                }
                store.setCurrency(id, 123456, 654321); byte[] changed = ZfStorage.bytes(store.live(id));
                ZfSave money = store.currency(id);
                check(money.gold == 123456 && money.brains == 654321, "currency write readback");
                boolean onlyCurrency = changed.length == original.length;
                for (int i = 0; i < changed.length; i++)
                    if ((i < 30 + 0x46 || i >= 30 + 0x4e) && changed[i] != original[i]) onlyCurrency = false;
                check(onlyCurrency && ZfSave.read(id, original).gold == 200, "only currency bytes change, input remains untouched");
                check(store.backups(id).size() == 2, "currency creates full automatic backup");
                byte[] corrupt = Arrays.copyOf(original, original.length); corrupt[0] = 13;
                reject(() -> store.importSave(id, new ByteArrayInputStream(corrupt)), "unsupported save refused");
                check(Arrays.equals(changed, ZfStorage.bytes(store.live(id))), "failed import preserves live bytes");
                byte[] duplicated = Arrays.copyOf(original, original.length);
                System.arraycopy(original, 30, duplicated, 200, 14);
                reject(() -> ZfSave.read(id, duplicated), "ambiguous player block refused");
                reject(() -> ZfSave.read(id, Arrays.copyOf(original, 50)), "truncated save refused");
                reject(() -> ZfSave.edit(id, original, -1, 0), "negative currency refused");
                byte[] shortSave = Arrays.copyOf(original, 30 + 0x5e);
                reject(() -> store.importSave(id, new ByteArrayInputStream(shortSave)), "raw import rejects missing active quest count");
                byte[] shortZip = backupZip(id, "sandbox/Documents/saveGame.bin2", Arrays.copyOf(original, 30 + 0x72));
                reject(() -> store.restore(id, new ByteArrayInputStream(shortZip)), "ZIP restore rejects incomplete quest progress");
                byte[] completeZip = backupZip(id, "sandbox/Documents/saveGame.bin2", original);
                // Our fixture has no ZIP comment. Its end record points to the first central header.
                int directory = ByteBuffer.wrap(completeZip).order(ByteOrder.LITTLE_ENDIAN).getInt(completeZip.length - 6);
                reject(() -> store.restore(id, new ByteArrayInputStream(completeZip, 0, directory)),
                    "restore rejects truncation after a complete save and before the ZIP directory");
                byte[] badCrc = completeZip.clone();
                badCrc[directory + 16] ^= 1;
                reject(() -> store.restore(id, new ByteArrayInputStream(badCrc)), "restore checks central directory CRC");
                byte[] badName = completeZip.clone();
                badName[directory + 46] = 'x';
                reject(() -> store.restore(id, new ByteArrayInputStream(badName)), "restore checks central directory names");
                File[] restoreStages = root.listFiles((dir, name) -> name.startsWith(".zf-restore-"));
                check(restoreStages != null && restoreStages.length == 0, "failed ZIP restore removes staged archives");
                check(Arrays.equals(changed, ZfStorage.bytes(store.live(id))) && store.backups(id).size() == 2,
                    "incomplete imports leave the live save and backup list intact");
                check(ZfSave.read("com.playforge.ZombieFarmChinese", shortSave).gold == 200,
                    "the ZFR quest layout is not imposed on other bundle IDs");
                byte[] zeroQuests = Arrays.copyOf(shortSave, shortSave.length);
                Arrays.fill(zeroQuests, 30 + 0x56, zeroQuests.length, (byte) 0);
                check(ZfSave.read(id, zeroQuests).gold == 200, "zero completed and zero active quests fit exactly");
                byte[] excessive = Arrays.copyOf(original, original.length);
                ByteBuffer.wrap(excessive).order(ByteOrder.LITTLE_ENDIAN).putInt(30 + 0x56, Integer.MAX_VALUE);
                reject(() -> ZfSave.read(id, excessive), "oversized completed quest count refused before arithmetic");
                ZfStorage.atomic(profile, "changed profile".getBytes(StandardCharsets.UTF_8));
                store.advance(id, 7200);
                try (InputStream in = new FileInputStream(manual)) { store.restore(id, in); }
                check(Arrays.equals(original, ZfStorage.bytes(store.live(id))), "backup restores exact save bytes");
                check(new String(ZfStorage.bytes(profile), StandardCharsets.UTF_8).equals("original profile")
                    && new String(ZfStorage.bytes(preferences), StandardCharsets.UTF_8).equals("original preferences"), "backup restores profile and preferences");
                check(store.settings(id).getLong("offset") == 3660, "backup restores cumulative clock");
                for (String prior : new String[]{"absent", "empty directories", "player files"}) {
                    ZfStorage.deleteTree(store.sandbox(id));
                    if (prior.equals("empty directories") && !preferences.getParentFile().mkdirs())
                        throw new IOException("Cannot create empty sandbox fixture");
                    if (prior.equals("player files")) {
                        ZfStorage.atomic(preferences, new byte[]{42});
                        ZfStorage.atomic(profile, new byte[]{65, 66});
                        store.advance(id, 60);
                    }
                    Set<File> earlier = recoveryCopies(manual);
                    int countBefore = store.backups(id).size();
                    try (InputStream in = new FileInputStream(manual)) { store.restore(id, in); }
                    check(Arrays.equals(original, ZfStorage.bytes(store.live(id))) && store.backups(id).size() == countBefore,
                        "first restore installs a full farm, prior=" + prior);
                    Set<File> copies = recoveryCopies(manual);
                    copies.removeAll(earlier);
                    if (prior.equals("player files")) {
                        check(copies.size() == 1, "main-less sandbox with player files is retained separately");
                        try (ZipFile zip = new ZipFile(copies.iterator().next());
                             InputStream prefs = zip.getInputStream(zip.getEntry("sandbox/Library/Preferences/game.plist"));
                             InputStream player = zip.getInputStream(zip.getEntry("sandbox/Documents/profile.txt"));
                             InputStream meta = zip.getInputStream(zip.getEntry("zf_backup.json"))) {
                            JSONObject saved = new JSONObject(new String(ZfIpa.readLimited(meta, 1024), StandardCharsets.UTF_8));
                            check(zip.getEntry("sandbox/Documents/saveGame.bin2") == null && saved.getLong("offset") == 3720
                                && Arrays.equals(ZfIpa.readLimited(prefs, 10), new byte[]{42})
                                && Arrays.equals(ZfIpa.readLimited(player, 10), new byte[]{65, 66}),
                                "recovery ZIP preserves original profile, preferences and clock");
                        }
                    } else check(copies.isEmpty(), "no recovery copy created for " + prior);
                }
                // Reject settings after the incoming sandbox is installed to exercise the rollback.
                File configFile = new File(root, "zf_manager.json");
                byte[] goodConfig = ZfStorage.bytes(configFile);
                JSONObject invalidConfig = new JSONObject(new String(goodConfig, StandardCharsets.UTF_8));
                invalidConfig.getJSONObject(id).put("family", "broken");
                ZfStorage.atomic(configFile, invalidConfig.toString().getBytes(StandardCharsets.UTF_8));
                ZfStorage.deleteTree(store.sandbox(id));
                ZfStorage.atomic(preferences, new byte[]{10, 20});
                try {
                    reject(() -> { try (InputStream in = new FileInputStream(manual)) { store.restore(id, in); } },
                        "settings failure rejects a partially installed restore");
                    check(!store.live(id).exists() && Arrays.equals(ZfStorage.bytes(preferences), new byte[]{10, 20}),
                        "settings failure restores the pre-existing preferences-only sandbox");
                } finally {
                    ZfStorage.atomic(configFile, goodConfig);
                    try (InputStream in = new FileInputStream(manual)) { store.restore(id, in); }
                }
                byte[] traversal = backupZip(id, "sandbox/../../escaped.bin", original);
                reject(() -> store.restore(id, new ByteArrayInputStream(traversal)), "zip traversal refused");
                check(!new File(root, "escaped.bin").exists() && Arrays.equals(original, ZfStorage.bytes(store.live(id))), "hostile backup leaves live data untouched");
                byte[] wrongId = backupZip("com.playforge.ZombieFarmChinese", "sandbox/Documents/saveGame.bin2", original);
                reject(() -> store.restore(id, new ByteArrayInputStream(wrongId)), "cross-game backup refused");
                byte[] imported = ZfSave.edit(id, original, 999, 888);
                store.importSave(id, new ByteArrayInputStream(imported));
                check(Arrays.equals(imported, ZfStorage.bytes(store.live(id))), "raw save import exact readback");
                checkDamagedFarmRecovery(store, id, manual);
                try (InputStream in = getTargetContext().getAssets().open(ZfStorage.BUNDLED)) {
                    ZfIpa added = store.importIpa(in, "测试版本.IPA");
                    List<ZfIpa> versions = store.versions();
                    check(versions.size() == 2 && versions.get(0).file.equals(ipa.file)
                        && versions.get(1).file.equals(added.file) && store.selected().file.equals(added.file),
                        "uppercase IPA appears in the version list after the bundled game");
                    check(added.file.getName().equals(bundledHash.substring(0, 12) + "_测试版本.IPA")
                        && added.name.equals("测试版本.IPA") && added.appId.equals(id),
                        "streamed import preserves the content fingerprint, label and app identity");
                    check(store.selectedFrom(versions) == versions.get(1)
                        && store.selectedFrom(Collections.singletonList(versions.get(0))) == versions.get(0)
                        && store.selectedFrom(Collections.emptyList()) == null,
                        "refresh reuses the scanned selection and falls back when it disappears");
                }
                store.select(ipa); check(store.selected().file.equals(ipa.file), "switch back to bundled version");
                int count = store.backups(id).size(); store.deleteBackup(id, manual);
                check(store.backups(id).size() == count - 1, "delete one backup");
                reject(() -> store.deleteBackup(id, store.live(id)), "bulk backup deletion cannot remove a live farm");
                checkNewFarm(store, id);
            }
            check(!store.gameRunning(), "lock released after operation");
            result.putString("stream", "\n" + report + "RESULT: PASS (" + checks + " checks)\n");
            finish(Activity.RESULT_OK, result);
        } catch (Throwable e) {
            StringWriter trace = new StringWriter(); e.printStackTrace(new PrintWriter(trace));
            result.putString("stream", "\n" + report + "RESULT: FAIL\n" + trace); finish(Activity.RESULT_CANCELED, result);
        } finally {
            try { ZfStorage.deleteTree(root); } catch (Exception ignored) {}
        }
    }
}
