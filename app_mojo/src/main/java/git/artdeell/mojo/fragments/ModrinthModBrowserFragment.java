package git.artdeell.mojo.fragments;

import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.ConnectivityManager;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import git.artdeell.mojo.MojoApplication;
import git.artdeell.mojo.Tools;
import git.artdeell.mojo.instances.Instance;
import git.artdeell.mojo.instances.Instances;
import git.artdeell.mojo.modding.modpacks.api.ModrinthApi;
import git.artdeell.mojo.modding.modpacks.models.ModDetail;
import git.artdeell.mojo.modding.modpacks.models.ModItem;
import git.artdeell.mojo.modding.modpacks.models.SearchFilters;
import git.artdeell.mojo.modding.modpacks.models.SearchResult;
import git.artdeell.mojo.utils.DownloadUtils;
import git.artdeell.mojo.utils.FileUtils;

import java.io.File;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;

/** Lightweight Modrinth project search and direct mod installation. */
public class ModrinthModBrowserFragment extends Fragment {
    public static final String TAG = "ModrinthModBrowserFragment";
    private static final int BG = Color.rgb(15, 23, 25), SURFACE = Color.rgb(29, 42, 44), ACCENT = Color.rgb(111, 218, 204), TEXT = Color.rgb(238, 246, 243), MUTED = Color.rgb(158, 180, 175);
    private LinearLayout mList;
    private EditText mSearch;
    private TextView mStatus;
    private final ModrinthApi mApi = new ModrinthApi();
    private String mContentType = "mod";
    private String mTargetFolder = "mods";

    public ModrinthModBrowserFragment() { super(); }

    @Nullable @Override
    public View onCreateView(@NonNull android.view.LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle state) {
        if (getArguments() != null) {
            mContentType = getArguments().getString("content_type", "mod");
            mTargetFolder = getArguments().getString("target_folder", "mods");
        }
        ScrollView scroll = new ScrollView(requireContext()); scroll.setFillViewport(true); scroll.setBackgroundColor(BG);
        LinearLayout root = new LinearLayout(requireContext()); root.setOrientation(LinearLayout.VERTICAL); root.setPadding(dp(16), dp(14), dp(16), dp(24)); scroll.addView(root);
        TextView back = text("‹  INSTANCE MANAGER", 12, ACCENT, true); back.setPadding(0, dp(8), 0, dp(12)); back.setOnClickListener(v -> getParentFragmentManager().popBackStack()); root.addView(back);
        String typeLabel = "mod".equals(mContentType) ? "Mods" : "resourcepack".equals(mContentType) ? "Resource packs" : "Shaders";
        root.addView(text("Discover " + typeLabel.toLowerCase(), 25, TEXT, true));
        root.addView(text("Find compatible projects from Modrinth and add them to your game.", 12, MUTED, false));
        LinearLayout hero = new LinearLayout(requireContext());
        hero.setOrientation(LinearLayout.VERTICAL);
        hero.setPadding(dp(14), dp(12), dp(14), dp(12));
        hero.setBackground(round(SURFACE, 14));
        TextView heroTitle = text("CURATED FOR YOUR INSTANCE", 10, ACCENT, true);
        hero.addView(heroTitle);
        Instance activeInstance = Instances.loadSelectedInstance();
        hero.addView(text(activeInstance == null ? "Select an instance to begin" : "Target · " + activeInstance.versionId, 13, TEXT, true));
        LinearLayout.LayoutParams heroParams = new LinearLayout.LayoutParams(-1, -2);
        heroParams.topMargin = dp(13);
        root.addView(hero, heroParams);
        LinearLayout searchRow = new LinearLayout(requireContext()); searchRow.setGravity(Gravity.CENTER_VERTICAL); searchRow.setPadding(0, dp(14), 0, dp(10));
        mSearch = new EditText(requireContext()); mSearch.setSingleLine(true); mSearch.setTextColor(TEXT); mSearch.setHintTextColor(MUTED); mSearch.setHint("Search " + typeLabel.toLowerCase()); mSearch.setBackground(round(SURFACE, 12)); mSearch.setPadding(dp(12), 0, dp(12), 0);
        searchRow.addView(mSearch, new LinearLayout.LayoutParams(0, dp(46), 1));
        Button search = button("Search"); search.setOnClickListener(v -> search(mSearch.getText().toString())); searchRow.addView(search); root.addView(searchRow);
        mStatus = text("Search for a project to get started.", 12, MUTED, false);
        mStatus.setPadding(dp(2), dp(3), 0, dp(8));
        root.addView(mStatus);
        mList = new LinearLayout(requireContext()); mList.setOrientation(LinearLayout.VERTICAL); root.addView(mList);
        mSearch.setOnEditorActionListener((v, action, event) -> { search(mSearch.getText().toString()); return true; });
        return scroll;
    }

    private void search(String query) {
        mStatus.setText("Searching Modrinth…"); mList.removeAllViews();
        Instance instance = Instances.loadSelectedInstance();
        if (instance == null) { mStatus.setText("Select an instance first."); return; }
        SearchFilters filters = new SearchFilters(); filters.isModpack = false; filters.projectType = mContentType; filters.name = query == null ? "" : query.trim();
        if (instance.versionId != null && !instance.versionId.startsWith("latest_")) filters.mcVersion = instance.versionId;
        MojoApplication.sExecutorService.execute(() -> {
            SearchResult result = mApi.searchMod(filters, null);
            Tools.runOnUiThread(() -> {
                if (!isAdded() || mList == null) return;
                mList.removeAllViews();
                if (result == null || result.results == null || result.results.length == 0) { mStatus.setText("No projects found. Check your connection or try another search."); return; }
                mStatus.setText(result.totalResultCount + " projects found · Modrinth");
                for (ModItem item : result.results) {
                    if (item.isModpack) continue;
                    LinearLayout project = new LinearLayout(requireContext());
                    project.setOrientation(LinearLayout.VERTICAL);
                    project.setPadding(dp(14), dp(13), dp(14), dp(12));
                    project.setBackground(round(SURFACE, 13));
                    LinearLayout heading = new LinearLayout(requireContext());
                    heading.setGravity(Gravity.CENTER_VERTICAL);
                    TextView name = text(item.title == null ? "Untitled project" : item.title, 14, TEXT, true);
                    heading.addView(name, new LinearLayout.LayoutParams(0, -2, 1));
                    heading.addView(text("MODRINTH  ↗", 9, ACCENT, true));
                    project.addView(heading);
                    TextView description = text(item.description == null ? "No description provided." : item.description, 11, MUTED, false);
                    description.setMaxLines(3);
                    description.setEllipsize(android.text.TextUtils.TruncateAt.END);
                    LinearLayout.LayoutParams descParams = new LinearLayout.LayoutParams(-1, -2);
                    descParams.topMargin = dp(5);
                    project.addView(description, descParams);
                    TextView action = text("VIEW COMPATIBLE VERSIONS  ›", 10, ACCENT, true);
                    LinearLayout.LayoutParams actionParams = new LinearLayout.LayoutParams(-1, -2);
                    actionParams.topMargin = dp(10);
                    project.addView(action, actionParams);
                    project.setOnClickListener(v -> showVersions(item));
                    mList.addView(project);
                    LinearLayout.LayoutParams gap = new LinearLayout.LayoutParams(-1, dp(8));
                    mList.addView(new View(requireContext()), gap);
                    project.setAlpha(0f);
                    project.setTranslationY(dp(8));
                    project.animate().alpha(1f).translationY(0).setDuration(190).setInterpolator(new DecelerateInterpolator()).start();
                }
            });
        });
    }

    private void showVersions(ModItem item) {
        mStatus.setText("Loading versions for " + item.title + "…");
        MojoApplication.sExecutorService.execute(() -> {
            ModDetail detail = mApi.getModDetails(item);
            Tools.runOnUiThread(() -> {
                if (!isAdded()) return;
                if (detail == null || detail.versionNames == null || detail.versionNames.length == 0) { mStatus.setText("No downloadable versions were found."); return; }
                showInstallTargets(item, detail);
            });
        });
    }

    private void showInstallTargets(ModItem item, ModDetail detail) {
        try {
            List<Instance> instances = Instances.loadAllInstances();
            if (instances.isEmpty()) { mStatus.setText("No instances found."); return; }
            String[] labels = new String[instances.size()];
            boolean[] checked = new boolean[instances.size()];
            Instance selected = Instances.loadSelectedInstance();
            for (int i = 0; i < instances.size(); i++) {
                Instance target = instances.get(i);
                labels[i] = (Tools.validOrNullString(target.name) == null ? "Minecraft" : target.name) + " · " + target.versionId;
                checked[i] = selected != null && selected.getGameDirectory().equals(target.getGameDirectory());
            }
            new AlertDialog.Builder(requireContext()).setTitle("Install " + item.title + " for which game versions?")
                    .setMultiChoiceItems(labels, checked, (dialog, which, isChecked) -> checked[which] = isChecked)
                    .setNegativeButton("Cancel", null)
                    .setPositiveButton("Install", (dialog, which) -> {
                        int installed = 0;
                        for (int i = 0; i < instances.size(); i++) {
                            if (!checked[i]) continue;
                            int versionIndex = findVersionFor(instances.get(i), detail);
                            if (versionIndex < 0) continue;
                            download(detail, versionIndex, instances.get(i)); installed++;
                        }
                        if (installed == 0) Toast.makeText(requireContext(), "No selected instance has a compatible version.", Toast.LENGTH_LONG).show();
                    }).show();
        } catch (Exception e) { Tools.showError(requireContext(), e); }
    }

    private int findVersionFor(Instance instance, ModDetail detail) {
        if (detail.versionNames == null || detail.versionNames.length == 0) return -1;
        if (instance.versionId == null || instance.versionId.startsWith("latest_")) return 0;
        if (detail.mcVersionNames == null) return -1;
        for (int i = 0; i < Math.min(detail.mcVersionNames.length, detail.versionUrls.length); i++) if (instance.versionId.equals(detail.mcVersionNames[i])) return i;
        return -1;
    }

    private void download(ModDetail detail, int index, Instance instance) {
        if (instance == null) { mStatus.setText("No instance selected."); return; }
        File mods = new File(instance.getGameDirectory(), mTargetFolder);
        try {
            FileUtils.ensureDirectory(mods);
            String path = new URL(detail.versionUrls[index]).getPath();
            String fileName = path.substring(path.lastIndexOf('/') + 1);
            fileName = FileUtils.escapeFileName(fileName);
            if (!fileName.contains(".")) fileName += "mod".equals(mContentType) ? ".jar" : ".zip";
            final String installedName = fileName;
            File destination = new File(mods, installedName);
            int suffix = 1;
            while (destination.exists()) {
                int dot = installedName.lastIndexOf('.');
                String base = dot > 0 ? installedName.substring(0, dot) : installedName;
                String extension = dot > 0 ? installedName.substring(dot) : "";
                destination = new File(mods, base + " (" + suffix++ + ")" + extension);
            }
            final File finalDestination = destination;
            mStatus.setText("Downloading " + finalDestination.getName() + "…");
            Runnable beginDownload = () -> MojoApplication.sExecutorService.execute(() -> {
                try {
                    DownloadUtils.downloadFile(detail.versionUrls[index], finalDestination);
                    Tools.runOnUiThread(() -> { if (isAdded()) mStatus.setText("Installed " + finalDestination.getName()); });
                } catch (Exception e) {
                    finalDestination.delete();
                    Tools.runOnUiThread(() -> { if (isAdded()) { mStatus.setText("Download failed: " + e.getMessage()); Tools.showError(requireContext(), e); } });
                }
            });
            ConnectivityManager connectivity = (ConnectivityManager) requireContext().getSystemService(Context.CONNECTIVITY_SERVICE);
            if (connectivity != null && connectivity.isActiveNetworkMetered()) {
                new AlertDialog.Builder(requireContext()).setTitle("Mobile data download")
                        .setMessage("This download may use mobile data. Continue?")
                        .setNegativeButton("Cancel", null)
                        .setPositiveButton("Download anyway", (dialog, which) -> beginDownload.run()).show();
            } else beginDownload.run();
        } catch (Exception e) { Tools.showError(requireContext(), e); }
    }

    private TextView text(String value, int size, int color, boolean bold) { TextView t = new TextView(requireContext()); t.setText(value); t.setTextSize(size); t.setTextColor(color); if (bold) t.setTypeface(Typeface.DEFAULT, Typeface.BOLD); return t; }
    private Button button(String value) { Button b = new Button(requireContext()); b.setText(value); b.setAllCaps(false); b.setTextSize(11); b.setTextColor(BG); b.setMinHeight(dp(44)); b.setBackground(round(ACCENT, 11)); return b; }
    private GradientDrawable round(int color, int radius) { GradientDrawable d = new GradientDrawable(); d.setColor(color); d.setCornerRadius(dp(radius)); return d; }
    private int dp(float value) { return (int)(value * getResources().getDisplayMetrics().density + 0.5f); }
}
