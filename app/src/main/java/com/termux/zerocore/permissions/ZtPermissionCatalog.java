package com.termux.zerocore.permissions;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Permission model table: feature -> permission -> request channel ->
 * degradation when denied. This is the single source the denial
 * messages and the report use; feature entries request through
 * {@link ZtPermissions} with the same names.
 *
 * <p>Kind: RUNTIME = system dialog; SPECIAL = own settings page, re-check on
 * return; NORMAL = granted at install, listed for transparency.
 */
public final class ZtPermissionCatalog {

    public enum Kind { RUNTIME, SPECIAL, NORMAL }

    public static final class Entry {
        public final String section;
        public final String permission;
        public final String title;
        public final String purpose;
        public final Kind kind;

        Entry(String section, String permission, String title, String purpose, Kind kind) {
            this.section = section;
            this.permission = permission;
            this.title = title;
            this.purpose = purpose;
            this.kind = kind;
        }
    }

    private static final List<Entry> ENTRIES = new ArrayList<>();

    private static void add(String section, String permission, String title,
                            String purpose, Kind kind) {
        ENTRIES.add(new Entry(section, permission, title, purpose, kind));
    }

    static {
        // 文件与存储：旧 READ/WRITE_EXTERNAL_STORAGE 在 targetSdk 37 已失效，
        // 等价能力 = 所有文件访问（特殊权限）+ 细粒度媒体权限。
        add("文件与存储", ZtPermissions.MANAGE_EXTERNAL_STORAGE, "所有文件访问",
                "内置文件浏览器、备份恢复、FTP、工作站文件、终端访问 /sdcard 全部目录。旧版“存储”权限在新系统上的等价入口，在系统设置页单独开启。",
                Kind.SPECIAL);
        add("文件与存储", ZtPermissions.READ_MEDIA_IMAGES, "读取图片",
                "图片选择、壁纸/背景设置、工作站相册。不开所有文件访问时也能读图片库。", Kind.RUNTIME);
        add("文件与存储", ZtPermissions.READ_MEDIA_VIDEO, "读取视频",
                "视频选择与工作站媒体访问。", Kind.RUNTIME);
        add("文件与存储", ZtPermissions.READ_MEDIA_AUDIO, "读取音频",
                "音频文件选择与工作站媒体访问。", Kind.RUNTIME);
        add("文件与存储", ZtPermissions.READ_MEDIA_VISUAL_USER_SELECTED, "部分照片和视频",
                "Android 14+ 部分媒体访问：只授权选中的照片/视频。", Kind.RUNTIME);
        add("文件与存储", ZtPermissions.ACCESS_MEDIA_LOCATION, "媒体位置信息",
                "读取照片 EXIF 位置（工作站/AI 调试查图时）。", Kind.RUNTIME);
        add("文件与存储", ZtPermissions.MANAGE_MEDIA, "管理媒体",
                "批量修改/删除媒体库文件（文件管理器整理相册）。", Kind.SPECIAL);

        add("通知与后台", ZtPermissions.POST_NOTIFICATIONS, "通知",
                "终端会话、下载、FTP/工作站服务状态通知。拒绝后服务仍运行但通知不显示。", Kind.RUNTIME);
        add("通知与后台", ZtPermissions.REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, "忽略电池优化",
                "长时间编译、下载、定时任务、后台服务不被系统杀掉。", Kind.SPECIAL);
        add("通知与后台", ZtPermissions.SCHEDULE_EXACT_ALARM, "精确闹钟",
                "定时执行命令在准确时间触发。", Kind.SPECIAL);
        add("通知与后台", ZtPermissions.PACKAGE_USAGE_STATS, "使用情况访问",
                "工作站/AI 调试查询应用使用时长与前台应用。", Kind.SPECIAL);
        add("通知与后台", ZtPermissions.ACCESS_NOTIFICATION_POLICY, "勿扰模式访问",
                "工作站/AI 调试读写勿扰状态。", Kind.SPECIAL);
        add("通知与后台", ZtPermissions.WRITE_SETTINGS, "修改系统设置",
                "工作站/AI 调试修改亮度等系统设置项。", Kind.SPECIAL);

        add("悬浮窗与安装", ZtPermissions.SYSTEM_ALERT_WINDOW, "悬浮窗（在其他应用上层显示）",
                "ADB 悬浮控制、悬浮终端、扫码与快捷面板。", Kind.SPECIAL);
        add("悬浮窗与安装", ZtPermissions.REQUEST_INSTALL_PACKAGES, "安装未知应用",
                "插件包、APK 文件、应用内更新的安装。", Kind.SPECIAL);

        add("相机与录音", ZtPermissions.CAMERA, "相机",
                "扫码、工作站摄像头、AI 调试拍照。", Kind.RUNTIME);
        add("相机与录音", ZtPermissions.RECORD_AUDIO, "录音",
                "工作站/AI 调试录音、语音输入类终端工具。", Kind.RUNTIME);

        add("电话短信与联系人", ZtPermissions.READ_SMS, "读取短信",
                "工作站/AI 调试短信列表。", Kind.RUNTIME);
        add("电话短信与联系人", ZtPermissions.SEND_SMS, "发送短信",
                "工作站/AI 调试发短信。", Kind.RUNTIME);
        add("电话短信与联系人", ZtPermissions.READ_CONTACTS, "读取联系人",
                "工作站/AI 调试联系人列表。", Kind.RUNTIME);
        add("电话短信与联系人", ZtPermissions.WRITE_CONTACTS, "写入联系人",
                "工作站/AI 调试新增/修改联系人。", Kind.RUNTIME);
        add("电话短信与联系人", ZtPermissions.READ_PHONE_STATE, "电话状态",
                "工作站/AI 调试设备与通话状态。", Kind.RUNTIME);
        add("电话短信与联系人", ZtPermissions.READ_PHONE_NUMBERS, "本机号码",
                "工作站/AI 调试读取本机号码。", Kind.RUNTIME);
        add("电话短信与联系人", ZtPermissions.CALL_PHONE, "拨打电话",
                "工作站/AI 调试直接拨号。", Kind.RUNTIME);
        add("电话短信与联系人", ZtPermissions.ANSWER_PHONE_CALLS, "接听电话",
                "工作站/AI 调试接听来电。", Kind.RUNTIME);
        add("电话短信与联系人", ZtPermissions.READ_CALL_LOG, "读取通话记录",
                "工作站/AI 调试通话记录。", Kind.RUNTIME);
        add("电话短信与联系人", ZtPermissions.WRITE_CALL_LOG, "写入通话记录",
                "工作站/AI 调试修改通话记录。", Kind.RUNTIME);
        add("电话短信与联系人", ZtPermissions.READ_CALENDAR, "读取日历",
                "工作站/AI 调试日程查询。", Kind.RUNTIME);
        add("电话短信与联系人", ZtPermissions.WRITE_CALENDAR, "写入日历",
                "工作站/AI 调试创建日程。", Kind.RUNTIME);

        add("定位与附近设备", ZtPermissions.ACCESS_COARSE_LOCATION, "粗略定位",
                "工作站/AI 调试定位、Wi-Fi 扫描结果。", Kind.RUNTIME);
        add("定位与附近设备", ZtPermissions.ACCESS_FINE_LOCATION, "精确定位",
                "工作站/AI 调试 GPS 定位。", Kind.RUNTIME);
        add("定位与附近设备", ZtPermissions.ACCESS_BACKGROUND_LOCATION, "后台定位",
                "后台持续定位（需先授予精确定位，再单独申请）。", Kind.RUNTIME);
        add("定位与附近设备", ZtPermissions.BLUETOOTH_CONNECT, "蓝牙连接",
                "蓝牙设备连接与串口类终端工具。", Kind.RUNTIME);
        add("定位与附近设备", ZtPermissions.BLUETOOTH_SCAN, "蓝牙扫描",
                "扫描附近蓝牙设备。", Kind.RUNTIME);
        add("定位与附近设备", ZtPermissions.BLUETOOTH_ADVERTISE, "蓝牙广播",
                "作为蓝牙外设广播。", Kind.RUNTIME);
        add("定位与附近设备", ZtPermissions.NEARBY_WIFI_DEVICES, "附近 Wi-Fi 设备",
                "Wi-Fi 直连与附近设备发现。", Kind.RUNTIME);
        add("定位与附近设备", ZtPermissions.ACCESS_LOCAL_NETWORK, "本地网络",
                "安卓 17 局域网访问：工作站、FTP、code-server、VNC 等局域网服务被其他设备连接/主动连接局域网设备。",
                Kind.RUNTIME);

        add("传感器", ZtPermissions.BODY_SENSORS, "身体传感器",
                "心率等传感器数据（工作站/AI 调试）。", Kind.RUNTIME);
        add("传感器", ZtPermissions.BODY_SENSORS_BACKGROUND, "后台身体传感器",
                "后台读取身体传感器（需先授予身体传感器）。", Kind.RUNTIME);
        add("传感器", ZtPermissions.ACTIVITY_RECOGNITION, "活动识别",
                "步数与运动状态识别。", Kind.RUNTIME);
    }

    private ZtPermissionCatalog() {}

    public static List<Entry> entries() {
        return Collections.unmodifiableList(ENTRIES);
    }

    public static String titleOf(String permission) {
        String normalized = ZtPermissions.normalize(permission);
        for (Entry entry : ENTRIES) {
            if (entry.permission.equals(normalized)) return entry.title;
        }
        if (ZtPermissions.READ_EXTERNAL_STORAGE.equals(permission)
                || ZtPermissions.WRITE_EXTERNAL_STORAGE.equals(permission)) {
            return "存储（所有文件访问）";
        }
        String name = permission == null ? "" : permission;
        int dot = name.lastIndexOf('.');
        return dot >= 0 ? name.substring(dot + 1) : name;
    }

    /** All runtime permissions that can be batch-requested from the centre. */
    public static List<String> runtimePermissions() {
        List<String> result = new ArrayList<>();
        for (Entry entry : ENTRIES) {
            if (entry.kind == Kind.RUNTIME
                    && !ZtPermissions.isBackgroundOnly(entry.permission)) {
                result.add(entry.permission);
            }
        }
        return result;
    }
}
