package git.artdeell.mojo.fragments;

import android.app.AlertDialog;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.ConnectivityManager;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import git.artdeell.mojo.R;
import git.artdeell.mojo.Tools;
import git.artdeell.mojo.instances.Instance;
import git.artdeell.mojo.instances.Instances;
import git.artdeell.mojo.utils.FileUtils;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.IOException;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/** Central entry point for compatible Modrinth downloads and local world ZIP imports. */
public class DownloadCenterFragment extends Fragment {
    public static final String TAG = "DownloadCenterFragment";
    private static final int BG = Color.rgb(15, 23, 25), SURFACE = Color.rgb(29, 42, 44), ACCENT = Color.rgb(111, 218, 204), TEXT = Color.rgb(238, 246, 243), MUTED = Color.rgb(158, 180, 175);
    private TextView status;
    private final ActivityResultLauncher<String[]> worldPicker = registerForActivityResult(new ActivityResultContracts.OpenDocument(), this::importWorldZip);

    @Nullable @Override public View onCreateView(@NonNull android.view.LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle state) {
        ScrollView scroll = new ScrollView(requireContext()); scroll.setFillViewport(true); scroll.setBackgroundColor(BG);
        LinearLayout root = new LinearLayout(requireContext()); root.setOrientation(LinearLayout.VERTICAL); root.setPadding(dp(22), dp(18), dp(22), dp(24)); scroll.addView(root);
        TextView back = label("‹  BACK", 12, ACCENT, true); back.setPadding(0, 0, 0, dp(12)); back.setOnClickListener(v -> getParentFragmentManager().popBackStack()); root.addView(back);
        root.addView(label("Download center", 27, TEXT, true));
        root.addView(label("Discover content compatible with your selected Minecraft instance.", 13, MUTED, false));
        Instance active = Instances.loadSelectedInstance();
        LinearLayout activeCard = card(); activeCard.addView(label("CURRENT TARGET", 10, ACCENT, true));
        activeCard.addView(label(active == null ? "No instance selected" : safeName(active) + "  ·  " + active.versionId, 15, TEXT, true));
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(-1, -2); cp.topMargin = dp(18); root.addView(activeCard, cp);
        addCategory(root, "Mods", "Fabric, Forge, NeoForge and compatible mods", "mod", "mods", "▦");
        addCategory(root, "Shader packs", "Visual effects and shader packs", "shader", "shaderpacks", "✧");
        addCategory(root, "Resource packs", "Textures, sounds and UI packs", "resourcepack", "resourcepacks", "▧");
        addCategory(root, "Worlds", "Import a downloaded Minecraft world ZIP into this instance", null, "saves", "▤");
        status = label("Downloads are installed into the selected instance only.", 11, MUTED, false); status.setPadding(0, dp(12), 0, 0); root.addView(status);
        return scroll;
    }

    private void addCategory(LinearLayout root, String title, String subtitle, String type, String folder, String icon) {
        LinearLayout item = card(); item.setOrientation(LinearLayout.HORIZONTAL); item.setGravity(Gravity.CENTER_VERTICAL);
        TextView glyph = label(icon, 27, ACCENT, true); item.addView(glyph, new LinearLayout.LayoutParams(dp(54), -2));
        LinearLayout copy = new LinearLayout(requireContext()); copy.setOrientation(LinearLayout.VERTICAL);
        copy.addView(label(title, 16, TEXT, true)); copy.addView(label(subtitle, 11, MUTED, false));
        item.addView(copy, new LinearLayout.LayoutParams(0, -2, 1)); item.addView(label("›", 25, ACCENT, true));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2); p.topMargin = dp(10); root.addView(item, p);
        item.setOnClickListener(v -> {
            if ("Worlds".equals(title)) { worldPicker.launch(new String[]{"application/zip", "application/x-zip-compressed", "application/octet-stream"}); return; }
            Instance instance = Instances.loadSelectedInstance();
            if (instance == null) { Toast.makeText(requireContext(), "Select an instance first", Toast.LENGTH_LONG).show(); return; }
            Bundle args = new Bundle(); args.putString("content_type", type); args.putString("target_folder", folder);
            Tools.swapFragment(requireActivity(), ModrinthModBrowserFragment.class, ModrinthModBrowserFragment.TAG, args);
        });
    }

    private void importWorldZip(android.net.Uri uri) {
        if (uri == null || !isAdded()) return;
        Instance instance = Instances.loadSelectedInstance();
        if (instance == null) { Toast.makeText(requireContext(), "Select an instance first", Toast.LENGTH_LONG).show(); return; }
        File saves = new File(instance.getGameDirectory(), "saves");
        File temp = new File(requireContext().getCacheDir(), "world-import-" + System.currentTimeMillis());
        try {
            FileUtils.ensureDirectory(saves); FileUtils.ensureDirectory(temp);
            try (InputStream raw = requireContext().getContentResolver().openInputStream(uri); ZipInputStream zip = new ZipInputStream(raw)) {
                if (raw == null) throw new IOException("Could not read the selected ZIP file");
                ZipEntry entry; byte[] buffer = new byte[16384]; int read;
                while ((entry = zip.getNextEntry()) != null) {
                    File out = new File(temp, entry.getName());
                    String root = temp.getCanonicalPath() + File.separator;
                    if (!out.getCanonicalPath().startsWith(root)) throw new IOException("The ZIP contains an unsafe file path");
                    if (entry.isDirectory()) FileUtils.ensureDirectory(out);
                    else { File parent = out.getParentFile(); if (parent != null) FileUtils.ensureDirectory(parent); try (FileOutputStream stream = new FileOutputStream(out)) { while ((read = zip.read(buffer)) != -1) stream.write(buffer, 0, read); } }
                    zip.closeEntry();
                }
            }
            File worldRoot = findWorldRoot(temp, 0);
            if (worldRoot == null) throw new IOException("This ZIP doesn't appear to contain a Minecraft world (level.dat was not found)");
            String base = worldRoot.getName(); if (base == null || base.trim().isEmpty() || worldRoot.equals(temp)) base = "Imported World";
            File target = new File(saves, base); int n = 2; while (target.exists()) target = new File(saves, base + " (" + n++ + ")");
            if (!worldRoot.renameTo(target)) copyDirectory(worldRoot, target);
            org.apache.commons.io.FileUtils.deleteDirectory(temp);
            Toast.makeText(requireContext(), "Imported world: " + target.getName(), Toast.LENGTH_LONG).show();
            if (status != null) status.setText("World imported into " + target.getName());
        } catch (Exception e) {
            try { org.apache.commons.io.FileUtils.deleteDirectory(temp); } catch (Exception ignored) {}
            Tools.showError(requireContext(), e);
        }
    }

    private File findWorldRoot(File dir, int depth) {
        if (depth > 4) return null;
        File[] children = dir.listFiles(); if (children == null) return null;
        for (File child : children) if (child.isFile() && "level.dat".equalsIgnoreCase(child.getName())) return dir;
        for (File child : children) if (child.isDirectory()) { File found = findWorldRoot(child, depth + 1); if (found != null) return found; }
        return null;
    }
    private void copyDirectory(File from, File to) throws IOException {
        if (from.isDirectory()) { FileUtils.ensureDirectory(to); File[] files = from.listFiles(); if (files != null) for (File f : files) copyDirectory(f, new File(to, f.getName())); }
        else { try (InputStream in = new java.io.FileInputStream(from); FileOutputStream out = new FileOutputStream(to)) { byte[] b = new byte[16384]; int n; while ((n = in.read(b)) != -1) out.write(b, 0, n); } }
    }
    private String safeName(Instance i) { return Tools.validOrNullString(i.name) == null ? "Minecraft" : i.name; }
    private LinearLayout card() { LinearLayout l = new LinearLayout(requireContext()); l.setOrientation(LinearLayout.VERTICAL); l.setPadding(dp(16), dp(15), dp(16), dp(15)); GradientDrawable d = new GradientDrawable(); d.setColor(SURFACE); d.setCornerRadius(dp(15)); l.setBackground(d); return l; }
    private TextView label(String value, int size, int color, boolean bold) { TextView t = new TextView(requireContext()); t.setText(value); t.setTextSize(size); t.setTextColor(color); if (bold) t.setTypeface(Typeface.DEFAULT, Typeface.BOLD); return t; }
    private int dp(float v) { return (int)(v * getResources().getDisplayMetrics().density + .5f); }
}
