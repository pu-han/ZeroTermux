package com.termux.zerocore.drawer;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.text.TextUtils;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.cardview.widget.CardView;

import com.example.xh_lib.utils.UUtils;
import com.example.xh_lib.utils.UUtils2;
import com.termux.R;
import com.termux.app.TermuxActivity;
import com.termux.zerocore.config.ZTConstantConfig;
import com.termux.zerocore.zero.engine.ZeroCoreManage;
import com.termux.zerocore.ftp.new_ftp.utils.NetworkEnvironmentUtil;
import com.termux.zerocore.ftp.utils.UserSetManage;
import com.termux.zerocore.utils.FileIOUtils;
import com.termux.zerocore.view.ZtInsets;

import java.util.ArrayList;

import io.noties.markwon.Markwon;

/**
 * 左侧抽屉头部：品牌/版本行、IP、引擎与社群、数据包卡片。
 */
public final class ZtDrawerHeader implements View.OnClickListener {

    private final TermuxActivity activity;
    private final View root;
    private final View scrollView;
    private final CardView mainCard;
    private final TextView version;
    private final TextView engine;
    private final TextView ip;
    private final TextView qqGroup;
    private final TextView telegramGroup;
    private final CardView dataCard;
    private final CardView dataInfoCard;
    private final TextView dataInfoContent;
    private final ImageView dataArrow;

    public ZtDrawerHeader(TermuxActivity activity, View root) {
        this.activity = activity;
        this.root = root;
        this.scrollView = root.findViewById(R.id.scrollView_main);
        this.mainCard = root.findViewById(R.id.main_card);
        this.version = root.findViewById(R.id.version);
        this.engine = root.findViewById(R.id.eg_tv);
        this.ip = root.findViewById(R.id.ip_status);
        this.qqGroup = root.findViewById(R.id.qq_group_tv);
        this.telegramGroup = root.findViewById(R.id.telegram_group_tv);
        this.dataCard = root.findViewById(R.id.data_card);
        this.dataInfoCard = root.findViewById(R.id.data_info_card);
        this.dataInfoContent = root.findViewById(R.id.data_info_content);
        this.dataArrow = root.findViewById(R.id.open_image_data);
    }

    public void bind() {
        View.OnClickListener openSettings = v ->
            activity.startActivity(new Intent(activity, com.termux.zerocore.settings.ZtSettingsActivity.class));
        View settingsArrow = root == null ? null : root.findViewById(R.id.open_settings);
        if (settingsArrow != null) {
            settingsArrow.setOnClickListener(openSettings);
        }
        if (mainCard != null) {
            mainCard.setOnClickListener(openSettings);
        }
        if (qqGroup != null) {
            qqGroup.setOnClickListener(this);
        }
        if (telegramGroup != null) {
            telegramGroup.setOnClickListener(this);
        }
        if (version != null) {
            version.setOnClickListener(v -> com.termux.zerocore.update.UpdateChecker.INSTANCE.checkNow(activity));
        }
        refreshEngine();
        refreshDataPackage();
    }

    /** 抽屉每次打开：刷新 IP。 */
    public void onDrawerOpened() {
        refreshIp();
    }

    public void applyInsets(int top, int bottom) {
        ZtInsets.applyTopBottomMargins(scrollView, top, bottom);
    }

    public void refreshEngine() {
        if (version != null) {
            version.setText(UUtils2.INSTANCE.getVersionName(UUtils.getContext()));
        }
        if (engine == null) {
            return;
        }
        String engineVersion = ZeroCoreManage.getVersionName();
        engine.setText(UUtils.getString(R.string.engine_vision) + " : "
            + (TextUtils.isEmpty(engineVersion)
                ? UUtils.getString(R.string.engine_not_install)
                : engineVersion));
    }

    public void refreshIp() {
        if (ip == null) {
            return;
        }
        ArrayList<String> addresses = NetworkEnvironmentUtil.getLocalIpv4Addresses();
        if (addresses == null || addresses.isEmpty()) {
            String fallback = UUtils.getHostIP();
            ip.setText(TextUtils.isEmpty(fallback) ? UUtils.getString(R.string.未连接) : fallback);
            return;
        }
        StringBuilder builder = new StringBuilder();
        for (int i = 0; i < addresses.size(); i++) {
            if (i > 0) {
                builder.append('\n');
            }
            builder.append(addresses.get(i));
        }
        ip.setText(builder.toString());
    }

    public void refreshDataPackage() {
        String markdown = FileIOUtils.INSTANCE.getDataMessageFileString();
        if (dataCard == null || dataInfoCard == null) {
            return;
        }
        if (TextUtils.isEmpty(markdown)) {
            dataCard.setVisibility(View.GONE);
            dataInfoCard.setVisibility(View.GONE);
            return;
        }
        dataCard.setVisibility(View.VISIBLE);
        dataCard.setOnClickListener(v -> {
            boolean collapsed = dataInfoCard.getVisibility() == View.GONE;
            dataInfoCard.setVisibility(collapsed ? View.VISIBLE : View.GONE);
            if (dataArrow != null) {
                dataArrow.setRotation(collapsed ? 180 : 0);
            }
        });
        Markwon.builder(activity).build().setMarkdown(dataInfoContent, markdown);
    }

    @Override
    public void onClick(View v) {
        if (v.getId() == R.id.qq_group_tv) {
            UUtils.copyToClip(ZTConstantConfig.ContactInformation.ZT_QQ_GROUP);
        } else if (v.getId() == R.id.telegram_group_tv) {
            Intent intent = new Intent();
            intent.setData(Uri.parse(ZTConstantConfig.ContactInformation.ZT_TELEGRAM_GROUP));
            intent.setAction(Intent.ACTION_VIEW);
            try {
                activity.startActivity(intent);
            } catch (android.content.ActivityNotFoundException e) {
                android.widget.Toast.makeText(activity, "未找到可打开该链接的应用", android.widget.Toast.LENGTH_LONG).show();
            }
        }
    }
}
