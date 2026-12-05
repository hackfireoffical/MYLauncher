package git.artdeell.mojo.fragments;

import android.content.ContentResolver;
import android.content.Context;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.text.Editable;
import android.text.TextWatcher;
import android.text.format.DateFormat;
import android.text.format.Formatter;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.annotation.DrawableRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;

import git.artdeell.mojo.MojoApplication;
import git.artdeell.mojo.R;
import git.artdeell.mojo.Tools;
import git.artdeell.mojo.contracts.OpenDocumentWithExtension;
import git.artdeell.mojo.instances.Instance;
import git.artdeell.mojo.instances.InstanceIconProvider;
import git.artdeell.mojo.instances.Instances;
import git.artdeell.mojo.modding.content.ModrinthContent;
import git.artdeell.mojo.utils.FileUtils;
import git.artdeell.mojo.utils.ModInfoReader;
import git.artdeell.mojo.utils.UiAnim;

/**
 * Per-version management screen: overview with folder shortcuts, and file lists for
 * mods, saves, resource packs, shader packs and screenshots.
 */
public class VersionManagerFragment extends Fragment {
    public static final String TAG = "VersionManagerFragment";

    private enum Page {
        OVERVIEW(R.string.vm_tab_overview, R.drawable.ic_px_home, null),
        MODS(R.string.vm_tab_mods, R.drawable.ic_px_experiment, "mods"),
        SAVES(R.string.vm_tab_saves, R.drawable.ic_px_folder, "saves"),
        RESOURCE_PACKS(R.string.vm_tab_resourcepacks, R.drawable.ic_px_image, "resourcepacks"),
        SHADER_PACKS(R.string.vm_tab_shaderpacks, R.drawable.ic_px_image_renderer, "shaderpacks"),
        SCREENSHOTS(R.string.vm_tab_screenshots, R.drawable.ic_px_image, "screenshots");

        final int title;
        final int icon;
        final String directory;

        Page(@StringRes int title, @DrawableRes int icon, @Nullable String directory) {
            this.title = title;
            this.icon = icon;
            this.directory = directory;
        }
    }

    private Instance mInstance;
    private File mGameDir;
    private FrameLayout mContent;
    private LinearLayout mTabs;
    private Page mCurrentPage;
    private FilePageController mFilePage;

    private final ActivityResultLauncher<Object> mImportLauncher =
            registerForActivityResult(new OpenDocumentWithExtension("*"), uri -> {
                if (uri != null && mFilePage != null) mFilePage.importUri(uri);
            });

    public VersionManagerFragment() {
        super(R.layout.fragment_version_manager);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        mInstance = Instances.loadSelectedInstance();
        if (mInstance == null) {
            Toast.makeText(requireContext(), R.string.vm_no_instance, Toast.LENGTH_LONG).show();
            Tools.removeCurrentFragment(requireActivity());
            return;
        }
        mGameDir = mInstance.getGameDirectory();

        mContent = view.findViewById(R.id.vm_content);
        mTabs = view.findViewById(R.id.vm_tabs);
        TextView title = view.findViewById(R.id.vm_title);
        title.setText(getString(R.string.vm_title) + " - " + mInstance.name);
        view.findViewById(R.id.vm_back).setOnClickListener(v -> Tools.removeCurrentFragment(requireActivity()));

        LayoutInflater inflater = LayoutInflater.from(requireContext());
        List<View> tabViews = new ArrayList<>();
        for (Page page : Page.values()) {
            Button tab = (Button) inflater.inflate(R.layout.item_vm_tab, mTabs, false);
            tab.setText(page.title);
            tab.setCompoundDrawablesWithIntrinsicBounds(0, page.icon, 0, 0);
            tab.setTag(page);
            tab.setOnClickListener(v -> selectPage(page));
            mTabs.addView(tab);
            tabViews.add(tab);
        }
        UiAnim.staggerIn(tabViews.toArray(new View[0]));
        selectPage(Page.OVERVIEW);
    }

    private void selectPage(Page page) {
        if (page == mCurrentPage || mContent == null) return;
        mCurrentPage = page;
        for (int i = 0; i < mTabs.getChildCount(); i++) {
            View tab = mTabs.getChildAt(i);
            tab.setActivated(tab.getTag() == page);
        }
        mContent.removeAllViews();
        mFilePage = null;
        LayoutInflater inflater = LayoutInflater.from(requireContext());
        if (page == Page.OVERVIEW) {
            View overview = inflater.inflate(R.layout.view_vm_overview, mContent, false);
            mContent.addView(overview);
            setupOverview(overview);
            UiAnim.staggerChildren((ViewGroup) overview.findViewById(R.id.vm_overview_root));
        } else {
            View list = inflater.inflate(R.layout.view_vm_file_list, mContent, false);
            mContent.addView(list);
            mFilePage = new FilePageController(page, list);
            UiAnim.fadeIn(list);
        }
    }

    private void openContentBrowser(Page page) {
        String type;
        switch (page) {
            case RESOURCE_PACKS: type = ModrinthContent.TYPE_RESOURCE_PACK; break;
            case SHADER_PACKS: type = ModrinthContent.TYPE_SHADER; break;
            default: type = ModrinthContent.TYPE_MOD; break;
        }
        Bundle args = new Bundle();
        args.putString(ContentBrowserFragment.ARG_TYPE, type);
        Tools.swapFragment(requireActivity(), ContentBrowserFragment.class, ContentBrowserFragment.TAG, args);
    }

    private File subDirectory(String name) {
        return new File(mGameDir, name);
    }

    private void openFolder(File folder) {
        Context context = requireContext();
        if (FileUtils.ensureDirectorySilently(folder)) {
            Tools.openPath(context, folder, false);
        } else {
            Toast.makeText(context, R.string.vm_folder_missing, Toast.LENGTH_LONG).show();
        }
    }

    private void setupOverview(View root) {
        ((ImageView) root.findViewById(R.id.vm_instance_icon))
                .setImageDrawable(InstanceIconProvider.fetchIcon(getResources(), mInstance));
        ((TextView) root.findViewById(R.id.vm_instance_name)).setText(mInstance.name);
        ((TextView) root.findViewById(R.id.vm_instance_version)).setText(mInstance.versionId);

        root.findViewById(R.id.vm_action_edit).setOnClickListener(v ->
                Tools.swapFragment(requireActivity(), InstanceEditorFragment.class, InstanceEditorFragment.TAG, null));
        root.findViewById(R.id.vm_action_log).setOnClickListener(v -> Tools.shareLog(requireContext()));

        bindFolder(root, R.id.vm_folder_version, mGameDir);
        bindFolder(root, R.id.vm_folder_saves, subDirectory("saves"));
        bindFolder(root, R.id.vm_folder_resourcepacks, subDirectory("resourcepacks"));
        bindFolder(root, R.id.vm_folder_shaderpacks, subDirectory("shaderpacks"));
        bindFolder(root, R.id.vm_folder_mods, subDirectory("mods"));
        bindFolder(root, R.id.vm_folder_screenshots, subDirectory("screenshots"));
        bindFolder(root, R.id.vm_folder_logs, subDirectory("logs"));
        bindFolder(root, R.id.vm_folder_crash_reports, subDirectory("crash-reports"));
    }

    private void bindFolder(View root, int buttonId, File folder) {
        root.findViewById(buttonId).setOnClickListener(v -> openFolder(folder));
    }

    @Override
    public void onDestroyView() {
        mFilePage = null;
        mCurrentPage = null;
        super.onDestroyView();
    }

    /** One entry in a file list. */
    private static final class Entry {
        final File file;
        final boolean disabled;
        String title;
        final String subtitle;
        List<String> badges = Collections.emptyList();
        Bitmap icon;
        boolean infoRequested;

        Entry(File file, boolean disabled, String subtitle) {
            this.file = file;
            this.disabled = disabled;
            this.title = displayName(file, disabled);
            this.subtitle = subtitle;
        }

        private static String displayName(File file, boolean disabled) {
            String name = file.getName();
            if (disabled && name.endsWith(".disabled")) name = name.substring(0, name.length() - ".disabled".length());
            return name;
        }
    }

    private final class FilePageController {
        private final Page mPage;
        private final File mDirectory;
        private final ListView mList;
        private final TextView mEmpty;
        private final EditText mSearch;
        private final FileAdapter mAdapter = new FileAdapter();
        private final List<Entry> mAll = new ArrayList<>();
        private final List<Entry> mShown = new ArrayList<>();
        private boolean mFirstLoad = true;

        FilePageController(Page page, View root) {
            mPage = page;
            mDirectory = subDirectory(page.directory);
            mList = root.findViewById(R.id.vm_list);
            mEmpty = root.findViewById(R.id.vm_empty);
            mSearch = root.findViewById(R.id.vm_search);
            mList.setAdapter(mAdapter);

            Button importButton = root.findViewById(R.id.vm_import);
            Button downloadButton = root.findViewById(R.id.vm_download);
            Button refreshButton = root.findViewById(R.id.vm_refresh);
            boolean importable = page == Page.MODS || page == Page.RESOURCE_PACKS || page == Page.SHADER_PACKS;
            importButton.setVisibility(importable ? View.VISIBLE : View.GONE);
            downloadButton.setVisibility(importable ? View.VISIBLE : View.GONE);
            downloadButton.setOnClickListener(v -> openContentBrowser(page));
            importButton.setOnClickListener(v -> mImportLauncher.launch(null));
            refreshButton.setOnClickListener(v -> reload());

            mSearch.addTextChangedListener(new TextWatcher() {
                @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
                @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
                @Override public void afterTextChanged(Editable s) { applyFilter(); }
            });
            reload();
        }

        private boolean isAlive() {
            return isAdded() && mFilePage == this;
        }

        void reload() {
            MojoApplication.sExecutorService.execute(() -> {
                List<Entry> loaded = scan();
                Tools.runOnUiThread(() -> {
                    if (!isAlive()) return;
                    mAll.clear();
                    mAll.addAll(loaded);
                    applyFilter();
                    if (mFirstLoad) {
                        mFirstLoad = false;
                        UiAnim.staggerChildren(mList);
                    }
                });
            });
        }

        private List<Entry> scan() {
            List<Entry> result = new ArrayList<>();
            Context context = getContext();
            File[] files = mDirectory.listFiles();
            if (files == null || context == null) return result;
            Locale locale = Locale.getDefault();
            java.text.DateFormat dateFormat = DateFormat.getMediumDateFormat(context);
            for (File file : files) {
                String name = file.getName();
                if (name.startsWith(".")) continue;
                boolean disabled = false;
                if (mPage == Page.MODS) {
                    disabled = name.endsWith(".jar.disabled");
                    if (!disabled && !name.endsWith(".jar")) continue;
                } else if (mPage == Page.SAVES && !file.isDirectory()) {
                    continue;
                } else if (mPage == Page.SCREENSHOTS) {
                    String lower = name.toLowerCase(locale);
                    if (!lower.endsWith(".png") && !lower.endsWith(".jpg") && !lower.endsWith(".jpeg")) continue;
                }
                String subtitle;
                if (mPage == Page.MODS) {
                    subtitle = context.getString(R.string.vm_file_name, name);
                } else if (file.isDirectory()) {
                    subtitle = dateFormat.format(new Date(file.lastModified()));
                } else {
                    subtitle = Formatter.formatShortFileSize(context, file.length())
                            + " - " + dateFormat.format(new Date(file.lastModified()));
                }
                result.add(new Entry(file, disabled, subtitle));
            }
            if (mPage == Page.SCREENSHOTS) {
                Collections.sort(result, (a, b) -> Long.compare(b.file.lastModified(), a.file.lastModified()));
            } else {
                Collections.sort(result, (a, b) -> a.title.compareToIgnoreCase(b.title));
            }
            return result;
        }

        private void applyFilter() {
            String query = mSearch.getText().toString().trim().toLowerCase(Locale.ROOT);
            mShown.clear();
            for (Entry entry : mAll) {
                if (query.isEmpty() || entry.title.toLowerCase(Locale.ROOT).contains(query)) mShown.add(entry);
            }
            mAdapter.notifyDataSetChanged();
            mEmpty.setVisibility(mShown.isEmpty() ? View.VISIBLE : View.GONE);
        }

        private void requestInfo(Entry entry) {
            if (entry.infoRequested) return;
            if (mPage != Page.MODS && mPage != Page.SCREENSHOTS) return;
            entry.infoRequested = true;
            MojoApplication.sExecutorService.execute(() -> {
                if (mPage == Page.MODS) {
                    ModInfoReader.ModInfo info = ModInfoReader.read(entry.file);
                    Tools.runOnUiThread(() -> {
                        if (!isAlive()) return;
                        if (info.name != null) entry.title = info.name;
                        entry.badges = info.loaders;
                        entry.icon = info.icon;
                        mAdapter.notifyDataSetChanged();
                    });
                } else {
                    Bitmap thumbnail = decodeThumbnail(entry.file);
                    Tools.runOnUiThread(() -> {
                        if (!isAlive()) return;
                        entry.icon = thumbnail;
                        mAdapter.notifyDataSetChanged();
                    });
                }
            });
        }

        private Bitmap decodeThumbnail(File file) {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(file.getAbsolutePath(), bounds);
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inSampleSize = ModInfoReader.sampleSize(bounds.outWidth, bounds.outHeight);
            return BitmapFactory.decodeFile(file.getAbsolutePath(), options);
        }

        private void toggle(Entry entry, boolean enable) {
            String name = entry.file.getName();
            String target = enable
                    ? name.substring(0, name.length() - ".disabled".length())
                    : name + ".disabled";
            MojoApplication.sExecutorService.execute(() -> {
                boolean renamed = entry.file.renameTo(new File(mDirectory, target));
                Tools.runOnUiThread(() -> {
                    if (!isAdded()) return;
                    if (!renamed) {
                        Toast.makeText(requireContext(), R.string.vm_toggle_failed, Toast.LENGTH_LONG).show();
                    }
                    if (isAlive()) reload();
                });
            });
        }

        private void confirmDelete(Entry entry) {
            new AlertDialog.Builder(requireContext())
                    .setTitle(getString(R.string.vm_delete_title, entry.title))
                    .setMessage(R.string.vm_delete_message)
                    .setNegativeButton(android.R.string.cancel, null)
                    .setPositiveButton(R.string.global_delete, (d, w) -> delete(entry))
                    .show();
        }

        private void delete(Entry entry) {
            MojoApplication.sExecutorService.execute(() -> {
                boolean deleted = deleteRecursively(entry.file);
                Tools.runOnUiThread(() -> {
                    if (!isAdded()) return;
                    if (!deleted) {
                        Toast.makeText(requireContext(),
                                getString(R.string.vm_delete_failed, entry.title), Toast.LENGTH_LONG).show();
                    }
                    if (isAlive()) reload();
                });
            });
        }

        private boolean deleteRecursively(File file) {
            File[] children = file.listFiles();
            if (children != null) {
                for (File child : children) deleteRecursively(child);
            }
            return file.delete();
        }

        void importUri(Uri uri) {
            Context context = requireContext().getApplicationContext();
            ContentResolver resolver = context.getContentResolver();
            MojoApplication.sExecutorService.execute(() -> {
                String name = queryName(resolver, uri);
                boolean ok = false;
                File target = null;
                try {
                    FileUtils.ensureDirectory(mDirectory);
                    target = uniqueFile(mDirectory, name);
                    try (InputStream in = resolver.openInputStream(uri);
                         OutputStream out = new FileOutputStream(target)) {
                        if (in == null) throw new java.io.IOException("No stream");
                        byte[] buffer = new byte[16384];
                        int read;
                        while ((read = in.read(buffer)) != -1) out.write(buffer, 0, read);
                    }
                    ok = true;
                } catch (Exception e) {
                    if (target != null) target.delete();
                }
                final boolean success = ok;
                final String finalName = target != null ? target.getName() : name;
                Tools.runOnUiThread(() -> {
                    if (!isAdded()) return;
                    Toast.makeText(requireContext(),
                            success ? getString(R.string.vm_import_done, finalName) : getString(R.string.vm_import_failed),
                            Toast.LENGTH_LONG).show();
                    if (isAlive()) reload();
                });
            });
        }

        private String queryName(ContentResolver resolver, Uri uri) {
            try (Cursor cursor = resolver.query(uri, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
                if (cursor != null && cursor.moveToFirst()) {
                    String name = cursor.getString(0);
                    if (name != null && !name.isEmpty()) return FileUtils.escapeFileName(name);
                }
            } catch (Exception ignored) {
            }
            return "imported_" + System.currentTimeMillis();
        }

        private File uniqueFile(File directory, String name) {
            File candidate = new File(directory, name);
            if (!candidate.exists()) return candidate;
            int dot = name.lastIndexOf('.');
            String base = dot > 0 ? name.substring(0, dot) : name;
            String extension = dot > 0 ? name.substring(dot) : "";
            int counter = 1;
            while (candidate.exists()) {
                candidate = new File(directory, base + " (" + counter + ")" + extension);
                counter++;
            }
            return candidate;
        }

        private int fallbackIcon() {
            switch (mPage) {
                case SAVES: return R.drawable.ic_px_folder;
                case MODS: return R.drawable.ic_px_experiment;
                default: return R.drawable.ic_px_image;
            }
        }

        private final class FileAdapter extends BaseAdapter {
            @Override public int getCount() { return mShown.size(); }
            @Override public Entry getItem(int position) { return mShown.get(position); }
            @Override public long getItemId(int position) { return position; }

            @Override
            public View getView(int position, View convertView, ViewGroup parent) {
                View row = convertView;
                if (row == null) {
                    row = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_vm_file, parent, false);
                }
                Entry entry = getItem(position);
                ImageView icon = row.findViewById(R.id.vm_item_icon);
                TextView name = row.findViewById(R.id.vm_item_name);
                TextView subtitle = row.findViewById(R.id.vm_item_subtitle);
                LinearLayout badges = row.findViewById(R.id.vm_item_badges);
                android.widget.CheckBox check = row.findViewById(R.id.vm_item_check);
                ImageButton delete = row.findViewById(R.id.vm_item_delete);

                requestInfo(entry);

                if (entry.icon != null) {
                    icon.setImageBitmap(entry.icon);
                } else {
                    icon.setImageResource(fallbackIcon());
                }
                name.setText(entry.title);
                name.setAlpha(entry.disabled ? 0.5f : 1f);
                name.setPaintFlags(entry.disabled
                        ? name.getPaintFlags() | android.graphics.Paint.STRIKE_THRU_TEXT_FLAG
                        : name.getPaintFlags() & ~android.graphics.Paint.STRIKE_THRU_TEXT_FLAG);
                subtitle.setText(entry.subtitle);

                badges.removeAllViews();
                LayoutInflater inflater = LayoutInflater.from(row.getContext());
                for (String loader : entry.badges) {
                    TextView badge = (TextView) inflater.inflate(R.layout.view_vm_badge, badges, false);
                    badge.setText(loader);
                    badges.addView(badge);
                }

                check.setOnCheckedChangeListener(null);
                if (mPage == Page.MODS) {
                    check.setVisibility(View.VISIBLE);
                    check.setChecked(!entry.disabled);
                    check.setOnCheckedChangeListener((button, checked) -> toggle(entry, checked));
                } else {
                    check.setVisibility(View.GONE);
                }
                delete.setOnClickListener(v -> confirmDelete(entry));
                return row;
            }
        }
    }
}
