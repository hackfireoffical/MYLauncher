package git.artdeell.mojo.fragments;

import android.content.Context;
import android.graphics.Bitmap;
import android.os.Bundle;
import android.view.KeyEvent;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.AbsListView;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;

import git.artdeell.mojo.MojoApplication;
import git.artdeell.mojo.R;
import git.artdeell.mojo.Tools;
import git.artdeell.mojo.instances.Instance;
import git.artdeell.mojo.instances.Instances;
import git.artdeell.mojo.modding.content.ModrinthContent;
import git.artdeell.mojo.modding.modpacks.imagecache.ImageReceiver;
import git.artdeell.mojo.modding.modpacks.imagecache.ModIconCache;
import git.artdeell.mojo.utils.DownloadUtils;
import git.artdeell.mojo.utils.FileUtils;
import git.artdeell.mojo.utils.MobileDataGuard;
import git.artdeell.mojo.utils.UiAnim;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/** Browse Modrinth and download mods, resource packs or shader packs straight into the version. */
public class ContentBrowserFragment extends Fragment {
    public static final String TAG = "ContentBrowserFragment";
    public static final String ARG_TYPE = "content_type";

    private String mType = ModrinthContent.TYPE_MOD;
    private File mTargetDir;
    private ModrinthContent.Target mTarget;

    private final List<ModrinthContent.Hit> mHits = new ArrayList<>();
    private final ModIconCache mIconCache = new ModIconCache();
    private final HitAdapter mAdapter = new HitAdapter();

    private EditText mSearch;
    private CheckBox mFilter;
    private ListView mList;
    private TextView mEmpty;
    private View mBusy;

    private int mGeneration;
    private int mOffset;
    private boolean mLoading;
    private boolean mEndReached;
    private int mActiveDownloads;

    public ContentBrowserFragment() {
        super(R.layout.fragment_content_browser);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        Instance instance = Instances.loadSelectedInstance();
        if (instance == null) {
            Toast.makeText(requireContext(), R.string.vm_no_instance, Toast.LENGTH_LONG).show();
            Tools.removeCurrentFragment(requireActivity());
            return;
        }
        Bundle args = getArguments();
        if (args != null && args.getString(ARG_TYPE) != null) mType = args.getString(ARG_TYPE);

        File gameDir = instance.getGameDirectory();
        mTargetDir = new File(gameDir, directoryFor(mType));
        mTarget = ModrinthContent.detectTarget(instance);

        TextView title = view.findViewById(R.id.cb_title);
        title.setText(titleFor(mType));
        view.findViewById(R.id.cb_back).setOnClickListener(v -> Tools.removeCurrentFragment(requireActivity()));
        mBusy = view.findViewById(R.id.cb_busy);
        mSearch = view.findViewById(R.id.cb_search);
        mList = view.findViewById(R.id.cb_list);
        mEmpty = view.findViewById(R.id.cb_empty);
        mFilter = view.findViewById(R.id.cb_filter);
        Button searchButton = view.findViewById(R.id.cb_search_button);

        String description = mTarget.describe();
        if (!description.isEmpty()) {
            mFilter.setText(getString(R.string.vm_cb_filter, description));
            mFilter.setVisibility(View.VISIBLE);
            mFilter.setOnCheckedChangeListener((button, checked) -> startSearch());
        }

        mList.setAdapter(mAdapter);
        mList.setOnItemClickListener((parent, row, position, id) -> chooseVersion(mHits.get(position)));
        mList.setOnScrollListener(new AbsListView.OnScrollListener() {
            @Override public void onScrollStateChanged(AbsListView view, int scrollState) {}
            @Override
            public void onScroll(AbsListView view, int first, int visible, int total) {
                if (total > 0 && first + visible >= total - 3) loadPage();
            }
        });
        searchButton.setOnClickListener(v -> startSearch());
        mSearch.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH
                    || (event != null && event.getKeyCode() == KeyEvent.KEYCODE_ENTER)) {
                startSearch();
                return true;
            }
            return false;
        });
        UiAnim.fadeIn(mList);
        startSearch();
    }

    @Override
    public void onDestroyView() {
        mGeneration++; // drop any in-flight results
        super.onDestroyView();
    }

    private static String directoryFor(String type) {
        switch (type) {
            case ModrinthContent.TYPE_RESOURCE_PACK: return "resourcepacks";
            case ModrinthContent.TYPE_SHADER: return "shaderpacks";
            default: return "mods";
        }
    }

    private static int titleFor(String type) {
        switch (type) {
            case ModrinthContent.TYPE_RESOURCE_PACK: return R.string.vm_cb_title_resourcepack;
            case ModrinthContent.TYPE_SHADER: return R.string.vm_cb_title_shader;
            default: return R.string.vm_cb_title_mod;
        }
    }

    private boolean filterActive() {
        return mFilter.getVisibility() == View.VISIBLE && mFilter.isChecked();
    }

    private void startSearch() {
        if (mList == null) return;
        mGeneration++;
        mHits.clear();
        mAdapter.notifyDataSetChanged();
        mOffset = 0;
        mEndReached = false;
        mLoading = false;
        mEmpty.setVisibility(View.GONE);
        loadPage();
    }

    private void loadPage() {
        if (mLoading || mEndReached || mList == null) return;
        mLoading = true;
        updateBusy();
        final int generation = mGeneration;
        final String query = mSearch.getText().toString().trim();
        final String mc = filterActive() ? mTarget.mcVersion : null;
        final String loader = filterActive() ? mTarget.loader : null;
        final int offset = mOffset;
        MojoApplication.sExecutorService.execute(() -> {
            List<ModrinthContent.Hit> page = ModrinthContent.search(mType, query, mc, loader, offset);
            Tools.runOnUiThread(() -> {
                if (!isAdded() || generation != mGeneration) return;
                mLoading = false;
                updateBusy();
                if (page == null) {
                    if (mHits.isEmpty()) showEmpty(R.string.vm_cb_error);
                    else Toast.makeText(requireContext(), R.string.vm_cb_error, Toast.LENGTH_SHORT).show();
                    return;
                }
                mOffset += page.size();
                if (page.size() < ModrinthContent.PAGE_SIZE) mEndReached = true;
                boolean first = mHits.isEmpty();
                mHits.addAll(page);
                mAdapter.notifyDataSetChanged();
                if (mHits.isEmpty()) showEmpty(R.string.vm_cb_no_results);
                else if (first) UiAnim.staggerChildren(mList);
            });
        });
    }

    private void showEmpty(int message) {
        mEmpty.setText(message);
        mEmpty.setVisibility(View.VISIBLE);
    }

    private void updateBusy() {
        if (mBusy == null) return;
        mBusy.setVisibility(mLoading || mActiveDownloads > 0 ? View.VISIBLE : View.INVISIBLE);
    }

    private void chooseVersion(ModrinthContent.Hit hit) {
        final String mc = filterActive() ? mTarget.mcVersion : null;
        final String loader = filterActive() ? mTarget.loader : null;
        mActiveDownloads++;
        updateBusy();
        MojoApplication.sExecutorService.execute(() -> {
            List<ModrinthContent.Version> versions = ModrinthContent.versions(hit.id, mType, mc, loader);
            Tools.runOnUiThread(() -> {
                mActiveDownloads--;
                if (!isAdded()) return;
                updateBusy();
                if (versions == null) {
                    Toast.makeText(requireContext(), R.string.vm_cb_error, Toast.LENGTH_LONG).show();
                    return;
                }
                if (versions.isEmpty()) {
                    Toast.makeText(requireContext(), R.string.vm_cb_no_versions, Toast.LENGTH_LONG).show();
                    return;
                }
                String[] names = new String[versions.size()];
                for (int i = 0; i < names.length; i++) names[i] = versions.get(i).name;
                new AlertDialog.Builder(requireContext())
                        .setTitle(getString(R.string.vm_cb_choose_version))
                        .setItems(names, (dialog, which) -> {
                            ModrinthContent.Version version = versions.get(which);
                            MobileDataGuard.confirm(requireContext(), () -> download(version));
                        })
                        .setNegativeButton(android.R.string.cancel, null)
                        .show();
            });
        });
    }

    private void download(ModrinthContent.Version version) {
        final Context appContext = requireContext().getApplicationContext();
        final File target = new File(mTargetDir, FileUtils.escapeFileName(version.fileName));
        mActiveDownloads++;
        updateBusy();
        Toast.makeText(appContext, appContext.getString(R.string.vm_cb_downloading, version.name), Toast.LENGTH_SHORT).show();
        MojoApplication.sExecutorService.execute(() -> {
            boolean ok = true;
            try {
                DownloadUtils.ensureSha1(target, version.sha1, () -> DownloadUtils.downloadFile(version.url, target));
            } catch (Exception e) {
                ok = false;
                target.delete();
            }
            final boolean success = ok;
            Tools.runOnUiThread(() -> {
                mActiveDownloads--;
                updateBusy();
                Toast.makeText(appContext,
                        success ? appContext.getString(R.string.vm_cb_downloaded, target.getName())
                                : appContext.getString(R.string.vm_cb_download_failed),
                        Toast.LENGTH_LONG).show();
            });
        });
    }

    /** Keeps an icon request tied to the row it was made for. */
    private static final class IconBinding implements ImageReceiver {
        final String hitId;
        final ImageView view;

        IconBinding(String hitId, ImageView view) {
            this.hitId = hitId;
            this.view = view;
        }

        @Override
        public void onImageAvailable(Bitmap image) {
            if (hitId.equals(view.getTag(R.id.cb_item_icon))) view.setImageBitmap(image);
        }
    }

    private final class HitAdapter extends BaseAdapter {
        @Override public int getCount() { return mHits.size(); }
        @Override public ModrinthContent.Hit getItem(int position) { return mHits.get(position); }
        @Override public long getItemId(int position) { return position; }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            View row = convertView;
            if (row == null) {
                row = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_content_hit, parent, false);
            }
            ModrinthContent.Hit hit = getItem(position);
            ((TextView) row.findViewById(R.id.cb_item_title)).setText(hit.title);
            TextView author = row.findViewById(R.id.cb_item_author);
            if (hit.author != null) {
                author.setText(getString(R.string.vm_cb_by, hit.author));
                author.setVisibility(View.VISIBLE);
            } else {
                author.setVisibility(View.GONE);
            }
            ((TextView) row.findViewById(R.id.cb_item_description)).setText(hit.description);

            ImageView icon = row.findViewById(R.id.cb_item_icon);
            icon.setTag(R.id.cb_item_icon, hit.id);
            icon.setImageResource(R.drawable.ic_px_image);
            if (hit.iconUrl != null) {
                mIconCache.getImage(new IconBinding(hit.id, icon), "modrinth_" + hit.id, hit.iconUrl);
            }
            return row;
        }
    }
}
