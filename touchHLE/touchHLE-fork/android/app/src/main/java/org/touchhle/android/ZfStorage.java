/* This Source Code Form is subject to the Mozilla Public License, v. 2.0. */
package org.touchhle.android;

import android.content.Context;
import android.util.AtomicFile;
import android.util.Log;
import org.json.JSONObject;
import java.io.*;
import java.nio.channels.*;
import java.nio.charset.StandardCharsets;
import java.security.DigestOutputStream;
import java.security.MessageDigest;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.zip.*;

/** Manager operations share an exclusive lock with the separate game process. */
public final class ZfStorage {
    public static final String BUNDLED = BuildConfig.BUNDLED_IPA_NAME;
    private static final String LEGACY_BUNDLED = "Zombie_Farm_v29fix.ipa";
    static final String DEFAULT_FAMILY = "iphone";
    static final String DEFAULT_SCALE = "3";
    private static final String SAVE_PATH = "Documents/saveGame.bin2";
    static final long MAX_GAME_EPOCH = 2147483000L;
    private static final int MAX_SAVE_BYTES = 16 * 1024 * 1024;
    private static final long MAX_BACKUP_DATA_BYTES = 128L * 1024 * 1024;
    static final long MAX_BACKUP_ARCHIVE_BYTES = 144L * 1024 * 1024;
    private static final int MAX_BACKUP_ENTRIES = 10000;
    private static final int MAX_BACKUP_METADATA_BYTES = 65536;
    public final File root, apps;
    private final Context context;
    private final File lockFile, bundledReceipt;
    public ZfStorage(Context context) throws IOException {
        this(context, context.getExternalFilesDir(null), new File(context.getFilesDir(), "zf_game.lock"),
            new File(context.getNoBackupFilesDir(), "zf_bundled_ipa.receipt"));
    }
    // Allows instrumentation to exercise real Android I/O in an isolated fixture directory.
    ZfStorage(Context context, File root, File lockFile) throws IOException {
        this(context, root, lockFile, new File(lockFile.getParentFile(), "zf_bundled_ipa.receipt"));
    }
    private ZfStorage(Context context, File root, File lockFile, File bundledReceipt) throws IOException {
        if (root == null) throw new IOException("应用存储暂不可用");
        this.context = context; this.root = root; this.lockFile = lockFile; this.bundledReceipt = bundledReceipt;
        apps = new File(root, "touchHLE_apps"); mkdir(apps);
    }
    public static final class Lease implements AutoCloseable {
        private final RandomAccessFile file; private final FileLock lock;
        Lease(RandomAccessFile file, FileLock lock) { this.file = file; this.lock = lock; }
        @Override public void close() throws IOException { try { lock.release(); } finally { file.close(); } }
    }
    public Lease lock() throws IOException {
        RandomAccessFile file = new RandomAccessFile(lockFile, "rw");
        try {
            FileLock lock = file.getChannel().tryLock();
            if (lock == null) throw new IOException("游戏正在运行，请先退出游戏再操作");
            return new Lease(file, lock);
        } catch (IOException | OverlappingFileLockException e) {
            file.close(); throw new IOException("游戏或存档操作正在进行，请稍后再试", e);
        }
    }
    public boolean gameRunning() {
        try (Lease ignored = lock()) { return false; } catch (IOException e) { return true; }
    }
    private static void mkdir(File file) throws IOException {
        if (!file.isDirectory() && !file.mkdirs()) throw new IOException("无法创建目录 " + file.getName());
    }
    public static byte[] bytes(File file) throws IOException {
        try (InputStream in = new FileInputStream(file)) { return ZfIpa.readLimited(in, MAX_SAVE_BYTES); }
    }
    static void atomic(File file, byte[] data) throws IOException {
        mkdir(file.getParentFile()); AtomicFile writer = new AtomicFile(file);
        FileOutputStream out = null;
        try { out = writer.startWrite(); out.write(data); writer.finishWrite(out); }
        catch (IOException e) { writer.failWrite(out); throw e; }
    }
    public static String hash(File file) throws Exception {
        try (InputStream in = new FileInputStream(file)) {
            return hash(in);
        }
    }
    private static String hash(InputStream in) throws Exception {
        MessageDigest sha = MessageDigest.getInstance("SHA-256");
        byte[] b = new byte[65536]; int n;
        while ((n = in.read(b)) != -1) sha.update(b, 0, n);
        return hex(sha.digest());
    }
    private static String hex(byte[] bytes) {
        StringBuilder s = new StringBuilder();
        for (byte b : bytes) s.append(String.format(Locale.ROOT, "%02x", b & 255));
        return s.toString();
    }
    /** Caller holds the lease. Return any integrity warning, including a successfully repaired deletion. */
    public String ensureBundled() {
        try { return checkAndInstallBundled(); }
        catch (Exception e) {
            Log.w("ZombieFarm", "Could not verify or restore the bundled IPA", e);
            return "无法校验或恢复内置的正式 IPA，请检查可用存储空间和文件。";
        }
    }
    private String checkAndInstallBundled() throws Exception {
        String expected = BuildConfig.BUNDLED_IPA_SHA256;
        File target = new File(apps, BUNDLED);
        String previous;
        try (InputStream in = new AtomicFile(bundledReceipt).openRead()) {
            previous = new String(ZfIpa.readLimited(in, 8192), StandardCharsets.UTF_8);
        } catch (FileNotFoundException firstInstall) { previous = ""; }
        // Android changes the installed APK location or update time on reinstall.
        // Only its immutable asset can reuse a receipt. Always hash the player's writable copy.
        String[] prior = previous.split("\n", -1);
        String previousName = prior.length == 4 ? prior[1] : LEGACY_BUNDLED;
        String installation = expected + "\n" + BUNDLED + "\n" + context.getApplicationInfo().sourceDir + "\n"
            + context.getPackageManager().getPackageInfo(context.getPackageName(), 0).lastUpdateTime;
        String installed = target.isFile() ? hash(target) : null;
        String warning = null;
        // AssetManager may merge assets from other packages. Check the actual installed base APK.
        try (ZipFile apk = new ZipFile(context.getApplicationInfo().sourceDir)) {
            ZipEntry entry = apk.getEntry("assets/" + BUNDLED);
            if (entry == null || entry.isDirectory()) return "APK 中缺少内置的正式 IPA。";
            if (expected.equals(installed)) {
                if (installation.equals(previous)) return null;
                try (InputStream asset = apk.getInputStream(entry)) {
                    if (!expected.equals(hash(asset))) return "APK 内置的 IPA 与正式版本不一致。";
                }
            } else {
                if (installed == null) {
                    if (target.exists() || (prior.length == 4 && BUNDLED.equals(previousName)) || new File(apps, BUNDLED + ".sha256").exists())
                        warning = "游戏目录中缺少内置的正式 IPA。";
                } else if (!previous.startsWith(installed + "\n")) {
                    warning = "游戏目录中的内置 IPA 已被替换或损坏。";
                }
                File temp = File.createTempFile("bundled-", ".tmp", apps);
                try {
                    MessageDigest sha = MessageDigest.getInstance("SHA-256");
                    try (InputStream asset = apk.getInputStream(entry); FileOutputStream out = new FileOutputStream(temp)) {
                        copy(asset, new DigestOutputStream(out, sha), 512L * 1024 * 1024);
                        out.getFD().sync();
                    }
                    if (!expected.equals(hex(sha.digest()))) return "APK 内置的 IPA 与正式版本不一致。";
                    android.system.Os.rename(temp.getPath(), target.getPath());
                } finally { temp.delete(); }
            }
        }
        if (!installation.equals(previous)) {
            if (!BUNDLED.equals(previousName)) {
                JSONObject preferences = config();
                if (previousName.equals(preferences.optString("selected")) && previousName.equals(new File(previousName).getName())) {
                    File old = new File(apps, previousName);
                    if (old.isFile()) {
                        String digest = hash(old);
                        if (prior.length == 4 ? digest.equals(prior[0]) : legacyBundled(digest))
                            writeConfig(preferences.put("selected", BUNDLED));
                    }
                }
            }
            atomic(bundledReceipt, installation.getBytes(StandardCharsets.UTF_8));
        }
        return warning == null ? null : warning + "已从 APK 恢复正式文件。";
    }
    // These versions predate the private installation receipt and used the same Android filename.
    private static boolean legacyBundled(String sha) {
        return sha.equals("e5951f945d23e88f25d0d1e7dc84e39ab524c566e28460173600ba05423c9ded")
            || sha.equals("7bb214498b149e11deca49c19e5a21b9aa7f763646537206b85cbbab86582ffc")
            || sha.equals("9c7a4cbafe0b7636b541f9d8f7d40bc7f0dcdd33c3440beba3fc3c731b718339");
    }
    private JSONObject config() throws Exception {
        AtomicFile file = new AtomicFile(new File(root, "zf_manager.json"));
        try (InputStream in = file.openRead()) {
            return new JSONObject(new String(ZfIpa.readLimited(in, 1024 * 1024), StandardCharsets.UTF_8));
        } catch (FileNotFoundException e) { return new JSONObject(); }
    }
    private void writeConfig(JSONObject config) throws Exception {
        atomic(new File(root, "zf_manager.json"), config.toString().getBytes(StandardCharsets.UTF_8));
    }
    public List<ZfIpa> versions() throws Exception {
        List<ZfIpa> result = new ArrayList<>(); File[] files = apps.listFiles();
        if (files != null) for (File file : files) {
            if (!hasIpaExtension(file.getName())) continue;
            try { result.add(ZfIpa.read(file)); } catch (Exception ignored) { /* never offer a damaged IPA */ }
        }
        Collections.sort(result, (left, right) -> {
            int bundledFirst = Boolean.compare(!left.file.getName().equals(BUNDLED),
                !right.file.getName().equals(BUNDLED));
            return bundledFirst == 0 ? left.name.compareTo(right.name) : bundledFirst;
        });
        return result;
    }
    private static boolean hasIpaExtension(String name) {
        return name.toLowerCase(Locale.ROOT).endsWith(".ipa");
    }
    private String selectedName() throws Exception {
        String name = config().optString("selected", BUNDLED);
        if (name.contains("/") || name.contains("\\")) throw new IOException("版本选择无效");
        return name;
    }
    ZfIpa selectedFrom(List<ZfIpa> available) throws Exception {
        if (available.isEmpty()) return null;
        String name = selectedName();
        for (ZfIpa ipa : available) if (ipa.file.getName().equals(name)) return ipa;
        return available.get(0);
    }
    public ZfIpa selected() throws Exception {
        File file = new File(apps, selectedName());
        try { return ZfIpa.read(file); }
        catch (Exception unavailable) {
            List<ZfIpa> available = versions();
            if (available.isEmpty()) throw new IOException("没有可运行的 IPA，可在游戏管理中导入版本。", unavailable);
            return available.get(0);
        }
    }
    public void select(ZfIpa ipa) throws Exception {
        if (!ipa.file.getCanonicalFile().getParentFile().equals(apps.getCanonicalFile()))
            throw new IOException("版本不在应用目录中");
        JSONObject config = config(); config.put("selected", ipa.file.getName()); writeConfig(config);
    }
    /** Caller holds the game lease. Remove only a version present in the manager's list. */
    public void deleteIpa(String name) throws Exception {
        if (BUNDLED.equalsIgnoreCase(name)) throw new IOException("当前内置 IPA 受保护，无法删除");
        List<ZfIpa> versions = versions();
        ZfIpa selected = selectedFrom(versions);
        for (ZfIpa item : versions) {
            if (!item.file.getName().equals(name)) continue;
            if (!item.file.getCanonicalFile().equals(new File(apps.getCanonicalFile(), name)))
                throw new IOException("版本路径无效");
            // Clear a selected filename before unlinking it, so reintroducing it later
            // cannot silently change which game the player launches.
            if (item == selected) writeConfig(config().put("selected", BUNDLED));
            if (!item.file.delete()) {
                if (item == selected) select(item);
                throw new IOException("无法删除该 IPA");
            }
            return;
        }
        throw new IOException("所选 IPA 已不存在");
    }
    public ZfIpa importIpa(InputStream in, String displayName) throws Exception {
        File temp = File.createTempFile("import-", ".tmp", apps);
        try {
            MessageDigest sha = MessageDigest.getInstance("SHA-256");
            try (FileOutputStream out = new FileOutputStream(temp)) {
                copy(in, new DigestOutputStream(out, sha), 512L * 1024 * 1024);
                out.getFD().sync();
            }
            String safeName = displayName.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]", "_");
            if (!hasIpaExtension(safeName)) safeName += ".ipa";
            if (safeName.length() > 100) safeName = safeName.substring(0, 96) + ".ipa";
            File target = new File(apps, hex(sha.digest()).substring(0, 12) + "_" + safeName);
            ZfIpa ipa = ZfIpa.read(temp, target);
            android.system.Os.rename(temp.getPath(), target.getPath());
            select(ipa); return ipa;
        } finally { temp.delete(); }
    }
    public JSONObject settings(String id) throws Exception {
        JSONObject app = config().optJSONObject(id);
        return app == null ? new JSONObject() : new JSONObject(app.toString());
    }
    public void settings(String id, JSONObject app) throws Exception {
        validate(app); JSONObject config = config(); config.put(id, app); writeConfig(config);
    }
    public static double scale(String value) {
        try {
            if (value.length() > 12 || !value.matches("[0-9]+(\\.[0-9]+)?|[0-9]+/[0-9]+"))
                throw new NumberFormatException();
            int slash = value.indexOf('/'), dot = value.indexOf('.');
            long numerator, denominator = 1;
            if (slash >= 0) {
                numerator = Long.parseLong(value.substring(0, slash));
                denominator = Long.parseLong(value.substring(slash + 1));
                if (denominator == 0 || denominator > 10000 || numerator > 10000)
                    throw new NumberFormatException();
            } else if (dot >= 0) {
                numerator = Long.parseLong(value.substring(0, dot) + value.substring(dot + 1));
                for (int digit = dot + 1; digit < value.length(); digit++) denominator *= 10;
            } else {
                numerator = Long.parseLong(value);
            }
            if (numerator < denominator || numerator > 6 * denominator)
                throw new NumberFormatException();
            // The emulator requires both parts of the reduced fraction to fit in a u32.
            long divisor = gcd(numerator, denominator);
            if (numerator / divisor > 0xffffffffL || denominator / divisor > 0xffffffffL)
                throw new NumberFormatException();
            return (double) numerator / denominator;
        } catch (NumberFormatException e) { throw new IllegalArgumentException("倍率请填 1～6 的小数或分数，例如 4、4.5、9/2"); }
    }
    private static long gcd(long left, long right) {
        while (right != 0) {
            long remainder = left % right;
            left = right;
            right = remainder;
        }
        return left;
    }
    static String validScaleOrDefault(String value) {
        try {
            scale(value);
            return value;
        } catch (IllegalArgumentException invalid) {
            return DEFAULT_SCALE;
        }
    }
    private static void validate(JSONObject app) throws Exception {
        if (!Arrays.asList("iphone", "ipad").contains(app.optString("family", DEFAULT_FAMILY)))
            throw new IllegalArgumentException("设备类型无效");
        scale(app.optString("scale", DEFAULT_SCALE));
        String fps = app.optString("fps", "60");
        if (!fps.equals("off")) {
            int number = Integer.parseInt(fps);
            if (number < 1 || number > 1000) throw new IllegalArgumentException("帧率请填 1～1000");
        }
        if (app.optLong("offset", 0) < 0) throw new IllegalArgumentException("累计跳过时间无效");
    }
    public long advance(String id, long seconds) throws Exception {
        return advance(id, seconds, settings(id));
    }
    long advance(String id, long seconds, JSONObject app) throws Exception {
        long after = advancedOffset(app.optLong("offset", 0), seconds);
        settings(id, app.put("offset", after));
        return after;
    }
    static long advancedOffset(long before, long seconds) {
        if (seconds < 0 || before < 0 || seconds > Long.MAX_VALUE - before
                || seconds + before > MAX_GAME_EPOCH - System.currentTimeMillis() / 1000)
            throw new IllegalArgumentException("累计时间超出游戏支持范围");
        return before + seconds;
    }
    public File sandbox(String id) throws IOException {
        if (!id.matches("com\\.playforge\\.[A-Za-z0-9.]+")) throw new IOException("应用标识无效");
        return new File(new File(root, "touchHLE_sandbox"), id);
    }
    public File live(String id) throws IOException { return new File(sandbox(id), SAVE_PATH); }
    private File farmDirectory(String id) throws IOException {
        File farm = sandbox(id);
        if (!farm.getCanonicalFile().equals(new File(new File(root.getCanonicalFile(), "touchHLE_sandbox"), id)))
            throw new IOException("农场目录无效");
        return farm;
    }
    public boolean hasFarmData(String id) throws IOException {
        File farm = farmDirectory(id);
        return farm.isDirectory() && (live(id).isFile() || containsFiles(farm));
    }
    private static boolean containsFiles(File directory) throws IOException {
        File[] entries = directory.listFiles();
        if (entries == null) throw new IOException("无法读取农场目录");
        for (File entry : entries) {
            if (!entry.getCanonicalFile().equals(new File(directory.getCanonicalFile(), entry.getName())))
                throw new IOException("存档路径无效");
            if (!entry.isDirectory() || containsFiles(entry)) return true;
        }
        return false;
    }
    /** A verified backup is published before the live sandbox is atomically detached. */
    public File resetFarm(String id) throws Exception {
        File farm = farmDirectory(id);
        if (!farm.isDirectory()) throw new IOException("当前没有可清空的农场");
        File backup = writeBackup(id, "新建农场前", true);
        if (backup == null) throw new IOException("当前没有可清空的农场");
        File retired = new File(root, ".zf-reset-" + UUID.randomUUID());
        android.system.Os.rename(farm.getPath(), retired.getPath());
        cleanupRestoreDirectory(retired);
        return backup;
    }
    public ZfSave currency(String id) throws Exception { return ZfSave.read(id, bytes(live(id))); }
    private File backupDir(String id) throws IOException { File dir = new File(new File(root, "zf_backups"), id); mkdir(dir); return dir; }
    public List<File> backups(String id) throws IOException {
        File[] files = backupDir(id).listFiles((dir, name) -> name.endsWith(".zip"));
        List<File> result = files == null ? new ArrayList<>() : new ArrayList<>(Arrays.asList(files));
        Collections.sort(result, (left, right) -> right.getName().compareTo(left.getName()));
        return result;
    }
    public File backup(String id, String kind) throws Exception {
        return writeBackup(id, kind, false);
    }
    private static long checkedBackupOffset(long offset) {
        if (offset < 0 || offset > MAX_GAME_EPOCH - System.currentTimeMillis() / 1000)
            throw new IllegalArgumentException("备份的累计时间无效");
        return offset;
    }
    private File writeBackup(String id, String kind, boolean preserveDamaged) throws Exception {
        File save = live(id);
        if (!save.isFile() && !preserveDamaged) throw new IOException("还没有存档，请先进入游戏创建存档");
        if (save.isFile() && save.length() > MAX_SAVE_BYTES) throw new IOException("存档大小超出限制");
        String stamp = new SimpleDateFormat("yyyyMMdd-HHmmss-SSS", Locale.ROOT).format(new Date());
        File directory = backupDir(id);
        File target = new File(directory, stamp + "_" + kind + "_" + UUID.randomUUID().toString().substring(0, 4) + ".zip");
        File temp = new File(target.getPath() + ".tmp");
        try {
            long offset = settings(id).optLong("offset", 0);
            try (FileOutputStream file = new FileOutputStream(temp); ZipOutputStream zip = new ZipOutputStream(file)) {
                JSONObject metadata = new JSONObject().put("format", 1).put("appId", id).put("offset", offset);
                zip.putNextEntry(new ZipEntry("zf_backup.json"));
                zip.write(metadata.toString().getBytes(StandardCharsets.UTF_8)); zip.closeEntry();
                zipDirectory(zip, sandbox(id), "sandbox/", new BackupLimits());
                zip.finish();
                file.getFD().sync();
            }
            if (temp.length() > MAX_BACKUP_ARCHIVE_BYTES) throw new IOException("备份文件大小超出限制");
            // Validate the bytes in the finished ZIP with the same checks used by restore.
            try (ZipFile archive = new ZipFile(temp)) {
                ZipEntry main = archive.getEntry("sandbox/" + SAVE_PATH);
                if (main == null) {
                    // A new sandbox can contain just empty directories. Only retain player files.
                    if (preserveDamaged && archive.size() == 1) return null;
                    throw new IllegalArgumentException("备份缺少主存档");
                }
                try (InputStream in = archive.getInputStream(main)) {
                    ZfSave.read(id, ZfIpa.readLimited(in, MAX_SAVE_BYTES));
                }
                checkedBackupOffset(offset);
            } catch (IllegalArgumentException damaged) {
                if (!preserveDamaged) throw damaged;
                // Keep the original sandbox available in the system Files app for manual recovery.
                File recovery = new File(directory, "recovery");
                mkdir(recovery);
                target = new File(recovery, target.getName());
            }
            android.system.Os.rename(temp.getPath(), target.getPath()); return target;
        } finally { temp.delete(); }
    }
    private static final class BackupLimits {
        // The writer and reader both include the metadata entry in this limit.
        private int entries = 1;
        private long remaining = MAX_BACKUP_DATA_BYTES;

        void nextEntry() throws IOException {
            if (++entries > MAX_BACKUP_ENTRIES) throw new IOException("备份包含过多文件");
        }
        void copyData(InputStream input, OutputStream output) throws IOException {
            remaining -= copy(input, output, remaining);
        }
    }
    private static void zipDirectory(ZipOutputStream zip, File dir, String prefix, BackupLimits limits) throws IOException {
        File[] children = dir.listFiles();
        if (children == null) throw new IOException("无法读取存档目录");
        for (File child : children) {
            if (!child.getCanonicalFile().equals(new File(dir.getCanonicalFile(), child.getName()))) throw new IOException("存档路径无效");
            if (child.isDirectory()) zipDirectory(zip, child, prefix + child.getName() + "/", limits);
            else {
                limits.nextEntry();
                zip.putNextEntry(new ZipEntry(prefix + child.getName()));
                try (InputStream in = new FileInputStream(child)) { limits.copyData(in, zip); }
                zip.closeEntry();
            }
        }
    }
    public File setCurrency(String id, int gold, int brains) throws Exception {
        File save = live(id); byte[] original = bytes(save), updated = ZfSave.edit(id, original, gold, brains);
        File backup = backup(id, "改货币前");
        try {
            atomic(save, updated);
            if (!Arrays.equals(bytes(save), updated)) throw new IOException("存档写入后校验失败");
        } catch (Exception e) { atomic(save, original); throw e; }
        return backup;
    }
    public void importSave(String id, InputStream in) throws Exception {
        byte[] imported = ZfIpa.readLimited(in, MAX_SAVE_BYTES); ZfSave.read(id, imported);
        File save = live(id); byte[] original = save.isFile() ? bytes(save) : null;
        if (original != null) writeBackup(id, "导入前", true);
        try {
            atomic(save, imported);
            if (!Arrays.equals(bytes(save), imported)) throw new IOException("导入后校验失败");
        } catch (Exception e) {
            if (original != null) atomic(save, original); else save.delete();
            throw e;
        }
    }
    public void restore(String id, InputStream input) throws Exception {
        File stage = new File(root, ".zf-restore-" + UUID.randomUUID()), incoming = new File(stage, "sandbox");
        File old = new File(sandbox(id).getPath() + ".before-restore-" + UUID.randomUUID());
        JSONObject oldSettings = settings(id);
        boolean moved = false, installed = false, committed = false;
        mkdir(stage);
        try {
            // ZipInputStream alone treats EOF between entries as a clean end of archive.
            // Keep the source alongside the staged farm so even document streams can be checked.
            File source = new File(stage, "backup.zip");
            try (FileOutputStream out = new FileOutputStream(source)) {
                copy(input, out, MAX_BACKUP_ARCHIVE_BYTES);
            }
            JSONObject metadata = null;
            Set<String> names = new HashSet<>();
            BackupLimits limits = new BackupLimits();
            try (ZipFile archive = new ZipFile(source);
                 ZipInputStream zip = new ZipInputStream(new BufferedInputStream(new FileInputStream(source)))) {
                if (archive.size() > MAX_BACKUP_ENTRIES) throw new IOException("备份包含过多文件");
                ZipEntry entry;
                while ((entry = zip.getNextEntry()) != null) {
                    String name = entry.getName();
                    if (!names.add(name) || name.contains("\\")) throw new IOException("备份目录无效");
                    ZipEntry indexed = archive.getEntry(name);
                    if (indexed == null || !name.equals(indexed.getName())) throw new IOException("备份文件目录不一致");
                    if (name.equals("zf_backup.json")) {
                        metadata = new JSONObject(new String(ZfIpa.readLimited(zip, MAX_BACKUP_METADATA_BYTES), StandardCharsets.UTF_8));
                    } else {
                        limits.nextEntry();
                        if (!name.startsWith("sandbox/")) throw new IOException("备份包含未知文件");
                        File target = new File(stage, name);
                        if (!target.getCanonicalPath().startsWith(incoming.getCanonicalPath() + File.separator))
                            throw new IOException("备份包含越界路径");
                        if (entry.isDirectory()) {
                            if (zip.read() != -1) throw new IOException("备份目录包含数据");
                            mkdir(target);
                        } else {
                            mkdir(target.getParentFile());
                            try (FileOutputStream out = new FileOutputStream(target)) {
                                limits.copyData(zip, out);
                            }
                        }
                    }
                    zip.closeEntry();
                    // Streaming to EOF verifies the data CRC and resolves any trailing descriptor.
                    if (entry.getCrc() != indexed.getCrc() || entry.getSize() != indexed.getSize()
                            || entry.getCompressedSize() != indexed.getCompressedSize() || entry.getMethod() != indexed.getMethod())
                        throw new IOException("备份文件校验失败，请重新获取完整备份");
                }
                if (names.size() != archive.size()) throw new IOException("备份文件数量不一致");
            } catch (ZipException | EOFException e) {
                throw new IOException("备份 ZIP 损坏或不完整，请重新获取完整备份", e);
            }
            if (metadata == null || metadata.optInt("format") != 1 || !id.equals(metadata.optString("appId")))
                throw new IOException("请选择当前游戏版本的 ZF 存档备份");
            ZfSave.read(id, bytes(new File(incoming, SAVE_PATH)));
            long offset = checkedBackupOffset(metadata.optLong("offset", -1));
            File current = sandbox(id); mkdir(current.getParentFile());
            if (current.exists()) {
                writeBackup(id, "恢复前", true);
                if (!current.renameTo(old)) throw new IOException("无法归档当前存档");
                moved = true;
            }
            if (!incoming.renameTo(current)) throw new IOException("无法安装备份存档");
            installed = true;
            settings(id, new JSONObject(oldSettings.toString()).put("offset", offset));
            committed = true;
        } catch (Exception e) {
            try {
                if (installed) android.system.Os.rename(sandbox(id).getPath(), incoming.getPath());
                if (moved) android.system.Os.rename(old.getPath(), sandbox(id).getPath());
            } catch (Exception rollback) {
                e.addSuppressed(rollback);
                throw new IOException("恢复失败，原存档保留在 " + old.getName(), e);
            }
            throw e;
        } finally {
            cleanupRestoreDirectory(stage);
            if (committed) cleanupRestoreDirectory(old);
        }
    }
    private static void cleanupRestoreDirectory(File directory) {
        try { deleteTree(directory); }
        catch (IOException e) { Log.w("ZfStorage", "Unable to remove restore directory " + directory, e); }
    }
    public void deleteBackup(String id, File file) throws IOException {
        if (!file.getCanonicalFile().getParentFile().equals(backupDir(id).getCanonicalFile())
                || !file.getName().endsWith(".zip") || !file.delete()) throw new IOException("无法删除该备份");
    }
    static long copy(InputStream in, OutputStream out, long maximum) throws IOException {
        byte[] b = new byte[65536]; int n; long size = 0;
        while ((n = in.read(b)) != -1) {
            size += n; if (size > maximum) throw new IOException("文件大小超出限制"); out.write(b, 0, n);
        }
        return size;
    }
    static void deleteTree(File file) throws IOException {
        if (!file.exists()) return;
        if (file.isDirectory()) {
            File[] children = file.listFiles();
            if (children == null) throw new IOException("无法读取临时目录");
            for (File child : children) {
                if (!child.getCanonicalFile().getParentFile().equals(file.getCanonicalFile())) throw new IOException("临时目录路径无效");
                deleteTree(child);
            }
        }
        if (!file.delete()) throw new IOException("无法删除临时文件 " + file.getName());
    }
}
