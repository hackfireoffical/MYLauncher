package git.artdeell.mojo.fragments;

import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.BitmapFactory;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.HorizontalScrollView;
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
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.HashSet;
import java.util.Set;

/** Instance library and per-instance game-file manager. */
public class InstanceManagerFragment extends Fragment {
    public static final String TAG = "InstanceManagerFragment";
    private static final int BG = Color.rgb(15, 23, 25);
    private static final int SURFACE = Color.rgb(29, 42, 44);
    private static final int SURFACE_2 = Color.rgb(37, 53, 55);
    private static final int ACCENT = Color.rgb(111, 218, 204);
    private static final int TEXT = Color.rgb(238, 246, 243);
    private static final int MUTED = Color.rgb(158, 180, 175);

    private LinearLayout mContent;
    private LinearLayout mSidebar;
    private LinearLayout mDetails;
    private String mTab = "Overview";
    private String mFilter = "All";
    private String mQuery = "";
    private final ActivityResultLauncher<String[]> mImportLauncher = registerForActivityResult(
            new ActivityResultContracts.OpenDocument(), this::importSelectedFile);

    public InstanceManagerFragment() { super(); }

    @Nullable
    @Override
    public View onCreateView(@NonNull android.view.LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle state) {
        LinearLayout landscape = new LinearLayout(requireContext());
        landscape.setOrientation(LinearLayout.HORIZONTAL);
        landscape.setBackgroundColor(BG);
        ScrollView leftScroll = new ScrollView(requireContext());
        leftScroll.setFillViewport(true);
        leftScroll.setBackgroundColor(BG);
        mSidebar = new LinearLayout(requireContext());
        mSidebar.setOrientation(LinearLayout.VERTICAL);
        mSidebar.setPadding(dp(18), dp(14), dp(12), dp(22));
        leftScroll.addView(mSidebar, new ScrollView.LayoutParams(-1, -2));
        landscape.addView(leftScroll, new LinearLayout.LayoutParams(0, -1, 0.37f));
        View divider = new View(requireContext()); divider.setBackgroundColor(Color.rgb(42, 59, 61));
        landscape.addView(divider, new LinearLayout.LayoutParams(dp(1), -1));
        ScrollView rightScroll = new ScrollView(requireContext());
        rightScroll.setFillViewport(true);
        rightScroll.setBackgroundColor(BG);
        mDetails = new LinearLayout(requireContext());
        mDetails.setOrientation(LinearLayout.VERTICAL);
        mDetails.setPadding(dp(16), dp(14), dp(20), dp(22));
        rightScroll.addView(mDetails, new ScrollView.LayoutParams(-1, -2));
        landscape.addView(rightScroll, new LinearLayout.LayoutParams(0, -1, 0.63f));
        mContent = mSidebar;
        return landscape;
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle state) { render(); }

    private void render() {
        if (mContent == null || !isAdded()) return;
        mSidebar.removeAllViews();
        mDetails.removeAllViews();
        mContent = mSidebar;
        header();
        mContent = mDetails;
        horizontalTabs(new String[]{"Overview", "Mods", "Worlds", "Resource packs", "Shaders", "Screenshots", "Servers", "Tasks", "Logs"});
        addGap(12);
        Instance selected = Instances.loadSelectedInstance();
        if (selected == null) {
            emptyState("No instance selected", "Create an instance to start managing game files.");
            return;
        }
        if ("Overview".equals(mTab)) renderOverview(selected);
        else renderFiles(selected, mTab);
        for (LinearLayout panel : new LinearLayout[]{mSidebar, mDetails}) for (int i = 0; i < panel.getChildCount(); i++) {
            View child = panel.getChildAt(i);
            child.setAlpha(0f);
            child.setTranslationY(dp(8));
            child.animate().alpha(1f).translationY(0).setStartDelay(Math.min(i * 24L, 160L))
                    .setDuration(210).setInterpolator(new DecelerateInterpolator()).start();
        }
    }

    private void header() {
        LinearLayout top = row();
        TextView back = label("‹  HOME", 12, ACCENT, true);
        back.setPadding(dp(10), dp(10), dp(14), dp(10));
        back.setOnClickListener(v -> Tools.backToMainMenu(requireActivity()));
        top.addView(back, new LinearLayout.LayoutParams(0, -2, 1));
        Button create = action("＋ New instance", true);
        create.setOnClickListener(v -> createInstance());
        top.addView(create);
        mContent.addView(top);
        TextView title = label("Instance manager", 25, TEXT, true);
        title.setPadding(0, dp(7), 0, dp(2));
        mContent.addView(title);
        mContent.addView(label("Manage versions, worlds and installed content", 12, MUTED, false));
        addGap(14);
        renderInstanceCards();
        addGap(12);
    }

    private void renderInstanceCards() {
        try {
            Instances display = Instances.loadDisplay();
            List<Instance> allInstances = Instances.loadAllInstances();
            LinearLayout strip = row();
            strip.setGravity(Gravity.CENTER_VERTICAL);
            for (int i = 0; i < display.list.size(); i++) {
                Instance instance = allInstances.get(i);
                File modsDir = new File(instance.getGameDirectory(), "mods");
                String[] modFiles = modsDir.list();
                boolean modded = (modFiles != null && modFiles.length > 0) || (instance.versionId != null && instance.versionId.toLowerCase().matches(".*-(fabric|forge|neoforge|quilt).*"));
                if ("Vanilla".equals(mFilter) && modded) continue;
                if ("Modded".equals(mFilter) && !modded) continue;
                final int index = i;
                LinearLayout card = new LinearLayout(requireContext());
                card.setOrientation(LinearLayout.VERTICAL);
                card.setPadding(dp(12), dp(10), dp(12), dp(10));
                card.setBackground(round(i == display.selectedIndex ? SURFACE_2 : SURFACE, 13, i == display.selectedIndex ? ACCENT : Color.TRANSPARENT, 1));
                String pinKey = String.valueOf(instance.name) + "::" + String.valueOf(instance.versionId);
                Set<String> pinned = new HashSet<>(requireContext().getSharedPreferences("instance_manager", Context.MODE_PRIVATE).getStringSet("pinned", Collections.emptySet()));
                LinearLayout titleRow = row();
                TextView name = label(Tools.validOrNullString(instance.name) == null ? "Minecraft" : instance.name, 13, TEXT, true);
                Button pin = mini(pinned.contains(pinKey) ? "★" : "☆");
                pin.setOnClickListener(v -> {
                    Set<String> updated = new HashSet<>(requireContext().getSharedPreferences("instance_manager", Context.MODE_PRIVATE).getStringSet("pinned", Collections.emptySet()));
                    if (!updated.add(pinKey)) updated.remove(pinKey);
                    requireContext().getSharedPreferences("instance_manager", Context.MODE_PRIVATE).edit().putStringSet("pinned", updated).apply();
                    render();
                });
                titleRow.addView(name, new LinearLayout.LayoutParams(0, -2, 1));
                titleRow.addView(pin);
                TextView version = label(instance.versionId == null ? "Unknown version" : instance.versionId, 11, MUTED, false);
                card.addView(titleRow); card.addView(version);
                card.setOnClickListener(v -> {
                    try { Instances.setSelectedInstance(instance); mTab = "Overview"; render(); }
                    catch (Exception e) { Tools.showError(requireContext(), e); }
                });
                strip.addView(card, new LinearLayout.LayoutParams(dp(190), -2));
                if (i < display.list.size() - 1) addSpacer(strip, 7);
            }
            HorizontalScrollView instancesScroll = new HorizontalScrollView(requireContext());
            instancesScroll.setHorizontalScrollBarEnabled(false);
            instancesScroll.addView(strip);
            mContent.addView(instancesScroll);
            TextView filters = label("FILTER  ·  " + mFilter + "     ▾", 11, ACCENT, true);
            filters.setPadding(dp(4), dp(10), dp(4), dp(3));
            filters.setOnClickListener(v -> new AlertDialog.Builder(requireContext()).setTitle("Show instances")
                    .setSingleChoiceItems(new String[]{"All", "Vanilla", "Modded"}, new String[]{"All", "Vanilla", "Modded"}.length == 0 ? 0 : ("Vanilla".equals(mFilter) ? 1 : "Modded".equals(mFilter) ? 2 : 0), (d, which) -> {
                        mFilter = new String[]{"All", "Vanilla", "Modded"}[which]; d.dismiss(); render();
                    }).show());
            mContent.addView(filters);
        } catch (IOException e) { emptyState("Couldn't load instances", e.getMessage()); }
    }

    private void renderOverview(Instance instance) {
        cardTitle("Selected instance");
        LinearLayout info = card();
        info.addView(label(Tools.validOrNullString(instance.name) == null ? "Minecraft instance" : instance.name, 19, TEXT, true));
        info.addView(label("Minecraft " + (instance.versionId == null ? "Unknown" : instance.versionId), 13, MUTED, false));
        info.addView(label(instance.sharedData ? "Shared game directory" : "Separate game directory", 11, MUTED, false));
        info.addView(label(instance.getGameDirectory().getAbsolutePath(), 10, MUTED, false));
        LinearLayout actions = row();
        Button edit = action("Edit instance", false);
        edit.setOnClickListener(v -> Tools.swapFragment(requireActivity(), InstanceEditorFragment.class, InstanceEditorFragment.TAG, null));
        Button open = action("Open folder", false);
        open.setOnClickListener(v -> Tools.openPath(requireContext(), instance.getGameDirectory(), false));
        actions.addView(edit, new LinearLayout.LayoutParams(0, dp(44), 1));
        addSpacer(actions, 8);
        actions.addView(open, new LinearLayout.LayoutParams(0, dp(44), 1));
        info.addView(actions);
        mContent.addView(info);
        addGap(12);
        cardTitle("At a glance");
        LinearLayout stats = row();
        String[][] statFolders = {{"Mods", "mods"}, {"Worlds", "saves"}, {"Packs", "resourcepacks"}, {"Shaders", "shaderpacks"}};
        for (String[] stat : statFolders) {
            File statDir = new File(instance.getGameDirectory(), stat[1]);
            File[] entries = statDir.listFiles();
            int count = entries == null ? 0 : entries.length;
            LinearLayout tile = new LinearLayout(requireContext());
            tile.setOrientation(LinearLayout.VERTICAL);
            tile.setPadding(dp(11), dp(10), dp(8), dp(10));
            tile.setBackground(round(SURFACE, 12, Color.TRANSPARENT, 0));
            tile.addView(label(String.valueOf(count), 19, ACCENT, true));
            tile.addView(label(stat[0], 10, MUTED, false));
            stats.addView(tile, new LinearLayout.LayoutParams(0, dp(62), 1));
            if (stat != statFolders[statFolders.length - 1]) addSpacer(stats, 6);
        }
        mContent.addView(stats);
        addGap(14);
        cardTitle("Quick access");
        String[][] quick = {{"Mods", "mods"}, {"Worlds", "saves"}, {"Resource packs", "resourcepacks"}, {"Shaders", "shaderpacks"}, {"Screenshots", "screenshots"}, {"Logs", "logs"}, {"Crash reports", "crash-reports"}};
        for (String[] item : quick) {
            LinearLayout line = row();
            TextView name = label(item[0], 14, TEXT, true);
            TextView arrow = label("OPEN  ›", 10, ACCENT, true);
            line.addView(name, new LinearLayout.LayoutParams(0, dp(44), 1));
            line.addView(arrow);
            line.setGravity(Gravity.CENTER_VERTICAL);
            line.setPadding(dp(13), 0, dp(13), 0);
            line.setBackground(round(SURFACE, 10, Color.TRANSPARENT, 0));
            line.setOnClickListener(v -> {
                if ("Logs".equals(item[0]) || "Crash reports".equals(item[0])) {
                    Tools.openPath(requireContext(), new File(instance.getGameDirectory(), item[1]), false);
                } else { mTab = item[0]; render(); }
            });
            mContent.addView(line);
            addGap(6);
        }
        addGap(10);
        Button delete = action("Delete instance", false);
        delete.setTextColor(Color.rgb(255, 139, 139));
        delete.setOnClickListener(v -> confirmDelete(instance));
        mContent.addView(delete);
    }

    private void renderFiles(Instance instance, String tab) {
        if ("Servers".equals(tab)) { renderServers(instance); return; }
        if ("Tasks".equals(tab)) { renderTasks(); return; }
        String folder = folderFor(tab);
        if (folder == null) { emptyState("Coming soon", "This section is not available yet."); return; }
        File directory = new File(instance.getGameDirectory(), folder);
        FileUtils.ensureDirectorySilently(directory);
        cardTitle(tab);
        LinearLayout controls = row();
        EditText search = new EditText(requireContext());
        search.setSingleLine(true);
        search.setTextColor(TEXT); search.setHintTextColor(MUTED); search.setHint("Search " + tab.toLowerCase());
        search.setBackground(round(SURFACE, 12, Color.TRANSPARENT, 0));
        search.setPadding(dp(12), 0, dp(12), 0);
        controls.addView(search, new LinearLayout.LayoutParams(0, dp(46), 1));
        Button importButton = action("＋ Import", true);
        importButton.setOnClickListener(v -> mImportLauncher.launch(new String[]{"*/*"}));
        controls.addView(importButton);
        mContent.addView(controls);
        addGap(10);
        LinearLayout list = new LinearLayout(requireContext());
        list.setOrientation(LinearLayout.VERTICAL);
        mContent.addView(list);
        Runnable update = () -> populateFiles(list, directory, tab, search.getText().toString());
        search.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int st, int c, int a) {}
            public void onTextChanged(CharSequence s, int st, int before, int count) { populateFiles(list, directory, tab, s.toString()); }
            public void afterTextChanged(Editable e) {}
        });
        update.run();
        if ("Mods".equals(tab) || "Resource packs".equals(tab) || "Shaders".equals(tab)) {
            addGap(12);
            final String contentType = "Mods".equals(tab) ? "mod" : "Resource packs".equals(tab) ? "resourcepack" : "shader";
            final String targetFolder = "Mods".equals(tab) ? "mods" : "Resource packs".equals(tab) ? "resourcepacks" : "shaderpacks";
            Button browse = action("Browse on Modrinth", true);
            browse.setOnClickListener(v -> {
                Bundle args = new Bundle(); args.putString("content_type", contentType); args.putString("target_folder", targetFolder);
                Tools.swapFragment(requireActivity(), ModrinthModBrowserFragment.class, ModrinthModBrowserFragment.TAG, args);
            });
            mContent.addView(browse);
            if ("Mods".equals(tab)) {
                addGap(6);
                Button packs = action("Browse modpacks", false);
                packs.setOnClickListener(v -> Tools.swapFragment(requireActivity(), SearchModFragment.class, SearchModFragment.TAG, null));
                mContent.addView(packs);
            }
        }
    }

    private void populateFiles(LinearLayout list, File directory, String tab, String query) {
        list.removeAllViews();
        File[] files = directory.listFiles();
        if (files == null) files = new File[0];
        List<File> sorted = new ArrayList<>();
        for (File file : files) if (file.getName().toLowerCase().contains(query.toLowerCase())) sorted.add(file);
        Collections.sort(sorted, Comparator.comparing(File::getName, String.CASE_INSENSITIVE_ORDER));
        TextView count = label(sorted.size() + (sorted.size() == 1 ? " item" : " items"), 10, MUTED, false);
        count.setPadding(dp(3), dp(2), 0, dp(8));
        list.addView(count);
        if (sorted.isEmpty()) {
            LinearLayout empty = card();
            empty.addView(label("Nothing here yet", 15, TEXT, true));
            empty.addView(label("Import files here or use the Modrinth browser to discover compatible content.", 11, MUTED, false));
            list.addView(empty); return;
        }
        Collections.sort(sorted, (a, b) -> {
            if (a.isDirectory() != b.isDirectory()) return a.isDirectory() ? -1 : 1;
            return String.CASE_INSENSITIVE_ORDER.compare(a.getName(), b.getName());
        });
        for (File file : sorted) {
            LinearLayout item = row();
            item.setGravity(Gravity.CENTER_VERTICAL);
            item.setPadding(dp(12), dp(7), dp(7), dp(7));
            item.setBackground(round(SURFACE, 11, Color.TRANSPARENT, 0));
            if ("Screenshots".equals(tab) && file.isFile() && file.getName().toLowerCase().matches(".*\\.(png|jpe?g|webp)$")) {
                ImageView preview = new ImageView(requireContext());
                preview.setScaleType(ImageView.ScaleType.CENTER_CROP);
                BitmapFactory.Options options = new BitmapFactory.Options(); options.inSampleSize = 8;
                preview.setImageBitmap(BitmapFactory.decodeFile(file.getAbsolutePath(), options));
                item.addView(preview, new LinearLayout.LayoutParams(dp(48), dp(48)));
            } else {
                TextView icon = label(file.isDirectory() ? "▰" : fileIcon(tab), 19, ACCENT, true);
                item.addView(icon, new LinearLayout.LayoutParams(dp(34), dp(38)));
            }
            LinearLayout details = new LinearLayout(requireContext()); details.setOrientation(LinearLayout.VERTICAL);
            TextView name = label(file.getName(), 12, TEXT, true);
            TextView size = label(file.isDirectory() ? "Folder" : readableSize(file.length()), 10, MUTED, false);
            details.addView(name); details.addView(size);
            item.addView(details, new LinearLayout.LayoutParams(0, -2, 1));
            if ("Mods".equals(tab) && file.isFile() && (file.getName().toLowerCase().endsWith(".jar") || file.getName().toLowerCase().endsWith(".jar.disabled"))) {
                boolean disabled = file.getName().toLowerCase().endsWith(".disabled");
                Button toggle = mini(disabled ? "OFF" : "ON");
                toggle.setOnClickListener(v -> toggleMod(file)); item.addView(toggle);
            }
            Button remove = mini("×");
            remove.setTextColor(Color.rgb(255, 145, 145));
            remove.setOnClickListener(v -> confirmDeleteFile(file, list, directory, tab, query)); item.addView(remove);
            item.setOnClickListener(v -> {
                if (file.isDirectory()) Tools.openPath(requireContext(), file, false);
                else Tools.openPath(requireContext(), file, false);
            });
            list.addView(item); addGap(6);
        }
    }

    private void importSelectedFile(Uri uri) {
        if (uri == null || !isAdded()) return;
        Instance instance = Instances.loadSelectedInstance();
        if (instance == null) return;
        String folder = folderFor(mTab);
        if (folder == null) return;
        try {
            File targetDir = new File(instance.getGameDirectory(), folder);
            FileUtils.ensureDirectory(targetDir);
            String name = Tools.getFileName(requireContext(), uri);
            if (name == null || name.trim().isEmpty()) name = "imported-file";
            File target = new File(targetDir, FileUtils.escapeFileName(name));
            if (target.exists()) {
                new AlertDialog.Builder(requireContext()).setTitle("Replace existing file?")
                        .setMessage(target.getName() + " already exists in this folder.")
                        .setNegativeButton("Keep existing", null)
                        .setPositiveButton("Replace", (dialog, which) -> copyImportedFile(uri, target)).show();
                return;
            }
            copyImportedFile(uri, target);
        } catch (Exception e) { Tools.showError(requireContext(), e); }
    }

    private void copyImportedFile(Uri uri, File target) {
        try (InputStream input = requireContext().getContentResolver().openInputStream(uri);
             FileOutputStream output = new FileOutputStream(target)) {
            if (input == null) throw new IOException("Could not open selected file");
            byte[] buffer = new byte[16384]; int read;
            while ((read = input.read(buffer)) != -1) output.write(buffer, 0, read);
            Toast.makeText(requireContext(), "Imported " + target.getName(), Toast.LENGTH_SHORT).show();
            render();
        } catch (Exception e) { Tools.showError(requireContext(), e); }
    }

    private void toggleMod(File file) {
        String name = file.getName();
        File target = name.endsWith(".disabled") ? new File(file.getParentFile(), name.substring(0, name.length() - 9))
                : new File(file.getParentFile(), name + ".disabled");
        if (!file.renameTo(target)) Toast.makeText(requireContext(), "Couldn't change mod state", Toast.LENGTH_SHORT).show();
        render();
    }

    private void confirmDeleteFile(File file, LinearLayout list, File dir, String tab, String query) {
        new AlertDialog.Builder(requireContext()).setTitle("Delete " + file.getName())
                .setMessage("This permanently deletes this item.")
                .setNegativeButton("Cancel", null).setPositiveButton("Delete", (d, w) -> {
                    try { if (file.isDirectory()) org.apache.commons.io.FileUtils.deleteDirectory(file); else if (!file.delete()) throw new IOException("Delete failed");
                        populateFiles(list, dir, tab, query);
                    } catch (Exception e) { Tools.showError(requireContext(), e); }
                }).show();
    }

    private void confirmDelete(Instance instance) {
        new AlertDialog.Builder(requireContext()).setTitle("Delete instance?")
                .setMessage("All worlds, mods, resource packs and files in this instance will be deleted.")
                .setNegativeButton("Cancel", null).setPositiveButton("Delete", (d, w) -> {
                    try {
                        Instances display = Instances.loadDisplay();
                        if (display.list.size() <= 1) {
                            Toast.makeText(requireContext(), "Keep at least one instance", Toast.LENGTH_LONG).show(); return;
                        }
                        Instances.removeInstance(instance);
                        Instances.setSelectedInstance(Instances.loadDisplay().list.get(0));
                        mTab = "Overview"; render();
                    } catch (Exception e) { Tools.showError(requireContext(), e); }
                }).show();
    }

    private void createInstance() {
        try {
            Instance instance = Instances.createDefaultInstance();
            Instances.setSelectedInstance(instance);
            mTab = "Overview"; render();
        } catch (Exception e) { Tools.showError(requireContext(), e); }
    }

    private void horizontalTabs(String[] tabs) {
        LinearLayout strip = row();
        strip.setGravity(Gravity.CENTER_VERTICAL);
        for (String tab : tabs) {
            Button button = mini(tab);
            button.setTextColor(tab.equals(mTab) ? BG : TEXT);
            button.setBackground(round(tab.equals(mTab) ? ACCENT : SURFACE_2, 18, Color.TRANSPARENT, 0));
            button.setOnClickListener(v -> { mTab = tab; render(); });
            strip.addView(button);
            addSpacer(strip, 5);
        }
        HorizontalScrollView horizontal = new HorizontalScrollView(requireContext());
        horizontal.setHorizontalScrollBarEnabled(false);
        horizontal.addView(strip);
        mContent.addView(horizontal);
    }

    private void emptyState(String title, String subtitle) {
        TextView t = label(title, 18, TEXT, true); t.setPadding(0, dp(24), 0, dp(6)); mContent.addView(t);
        mContent.addView(label(subtitle == null ? "" : subtitle, 12, MUTED, false));
    }
    private void cardTitle(String title) { TextView t = label(title, 16, TEXT, true); t.setPadding(dp(2), dp(4), 0, dp(9)); mContent.addView(t); }
    private LinearLayout card() { LinearLayout l = new LinearLayout(requireContext()); l.setOrientation(LinearLayout.VERTICAL); l.setPadding(dp(14), dp(14), dp(14), dp(14)); l.setBackground(round(SURFACE, 15, Color.TRANSPARENT, 0)); return l; }
    private LinearLayout row() { LinearLayout l = new LinearLayout(requireContext()); l.setOrientation(LinearLayout.HORIZONTAL); return l; }
    private TextView label(String text, int size, int color, boolean bold) { TextView t = new TextView(requireContext()); t.setText(text); t.setTextSize(size); t.setTextColor(color); if (bold) t.setTypeface(Typeface.DEFAULT, Typeface.BOLD); return t; }
    private Button action(String text, boolean primary) { Button b = new Button(requireContext()); b.setText(text); b.setTextSize(11); b.setAllCaps(false); b.setTextColor(primary ? BG : TEXT); b.setMinHeight(dp(42)); b.setPadding(dp(12), 0, dp(12), 0); b.setBackground(round(primary ? ACCENT : SURFACE_2, 12, Color.TRANSPARENT, 0)); return b; }
    private Button mini(String text) { Button b = new Button(requireContext()); b.setText(text); b.setTextSize(10); b.setAllCaps(false); b.setMinHeight(dp(34)); b.setMinimumHeight(dp(34)); b.setPadding(dp(8), 0, dp(8), 0); b.setTextColor(TEXT); b.setBackground(round(SURFACE_2, 10, Color.TRANSPARENT, 0)); return b; }
    private GradientDrawable round(int color, int radius, int stroke, int width) { GradientDrawable d = new GradientDrawable(); d.setColor(color); d.setCornerRadius(dp(radius)); if (width > 0) d.setStroke(dp(width), stroke); return d; }
    private void addGap(int height) { View v = new View(requireContext()); mContent.addView(v, new LinearLayout.LayoutParams(1, dp(height))); }
    private void addSpacer(LinearLayout parent, int width) { View v = new View(requireContext()); parent.addView(v, new LinearLayout.LayoutParams(dp(width), 1)); }
    private int dp(float value) { return (int)(value * getResources().getDisplayMetrics().density + 0.5f); }
    private void renderTasks() {
        cardTitle("Task center");
        List<git.artdeell.mojo.progresskeeper.ProgressKeeper.ActiveTask> tasks = git.artdeell.mojo.progresskeeper.ProgressKeeper.getActiveTasks();
        LinearLayout summary = row();
        summary.addView(label(tasks.isEmpty() ? "All caught up" : tasks.size() + " active task" + (tasks.size() == 1 ? "" : "s"), 18, TEXT, true), new LinearLayout.LayoutParams(0, dp(42), 1));
        Button refresh = mini("Refresh"); refresh.setOnClickListener(v -> render()); summary.addView(refresh);
        mContent.addView(summary);
        if (tasks.isEmpty()) {
            LinearLayout empty = card();
            empty.addView(label("No downloads or installations are running.", 13, MUTED, false));
            mContent.addView(empty); return;
        }
        for (git.artdeell.mojo.progresskeeper.ProgressKeeper.ActiveTask task : tasks) {
            LinearLayout taskCard = card();
            String title = task.key.replace("_", " ");
            taskCard.addView(label(title.substring(0, 1).toUpperCase() + title.substring(1), 14, TEXT, true));
            String detail = task.key;
            if (task.resourceId != -1) {
                try { detail = getString(task.resourceId, task.arguments); } catch (Exception ignored) { detail = task.key; }
            }
            taskCard.addView(label(detail, 11, MUTED, false));
            android.widget.ProgressBar progress = new android.widget.ProgressBar(requireContext(), null, android.R.attr.progressBarStyleHorizontal);
            progress.setMax(100);
            if (task.progress < 0) progress.setIndeterminate(true); else progress.setProgress(task.progress);
            taskCard.addView(progress, new LinearLayout.LayoutParams(-1, dp(5)));
            mContent.addView(taskCard); addGap(7);
        }
    }

    private void renderServers(Instance instance) {
        cardTitle("Saved servers");
        File serverFile = new File(instance.getGameDirectory(), "servers.dat");
        LinearLayout serverCard = card();
        serverCard.addView(label(serverFile.exists() ? "Server list found" : "No server list yet", 17, TEXT, true));
        serverCard.addView(label("Minecraft stores its multiplayer server list in servers.dat. Open the file with a compatible NBT viewer to inspect or edit entries.", 12, MUTED, false));
        Button open = action("Open servers.dat", true);
        open.setEnabled(serverFile.exists());
        open.setOnClickListener(v -> Tools.openPath(requireContext(), serverFile, false));
        serverCard.addView(open);
        mContent.addView(serverCard);
    }

    private String folderFor(String tab) { switch (tab) { case "Mods": return "mods"; case "Worlds": return "saves"; case "Resource packs": return "resourcepacks"; case "Shaders": return "shaderpacks"; case "Screenshots": return "screenshots"; case "Logs": return "logs"; default: return null; } }
    private String fileIcon(String tab) { return "Worlds".equals(tab) ? "◈" : "▧"; }
    private String readableSize(long size) { if (size < 1024) return size + " B"; if (size < 1024 * 1024) return String.format(java.util.Locale.US, "%.1f KB", size / 1024f); return String.format(java.util.Locale.US, "%.1f MB", size / (1024f * 1024f)); }
}
