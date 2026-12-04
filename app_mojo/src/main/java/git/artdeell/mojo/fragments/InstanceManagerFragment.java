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
