package com.termux.zerocore.bean;

public class ZTUserBean {
    // 是否打开ZT下载服务器
    private boolean isOpenDownloadFileServices = false;
    // 是否打开ZT电脑工作站 (Web 19999)
    private boolean isZtWorkstationEnabled = false;
    // 工作站：APP 启动时自动运行
    private boolean isZtWorkstationAutoStart = false;
    // 工作站：允许 Web 使用终端
    private boolean isZtWorkstationTerminalEnabled = false;
    // 工作站：允许 Web 使用摄像头
    private boolean isZtWorkstationCameraEnabled = false;
    // 工作站：允许 Web 使用文件
    private boolean isZtWorkstationFilesEnabled = false;
    // 工作站：允许 Web 使用电话/短信
    private boolean isZtWorkstationPhoneSmsEnabled = false;
    // 外部 AI 调试接口 (HTTP JSON 19998)
    private boolean isZtAiDebugEnabled = false;
    // 外部 AI 调试 7 位数字匹配码
    private String ztAiDebugMatchCode = "";
    // ZT电脑工作站访问码（12 位，局域网访问必填）
    private String ztWorkstationAccessCode = "";
    // 外部 AI 调试 Root 完全控制（需 su）
    private boolean isZtAiDebugRootEnabled = false;
    // 局域网能力开关（0.120.3 恢复：默认关=仅本机回环；用户显式开启后
    // 局域网可达且强制访问口令/token，不再硬编码禁用能力）
    private boolean isZtCodeServerLanEnabled = false;
    private String ztCodeServerPassword = "";
    private boolean isZtTtydLanEnabled = false;
    private String ztTtydPassword = "";
    private boolean isZtSocketLanEnabled = false;
    // 输入法调起侧边栏是否关闭
    private boolean inputMethodTriggerClose = false;
    // 美化设置关闭菜单
    private boolean styleTriggerOff = false;
    // 禁止工具箱显示
    private boolean isToolShow = false;
    //是否输出显示LOG
    private boolean isOutputLOG = false;
    //是否显示雪花
    private boolean isSnowflakeShow = false;
    //是否还原音量加减
    private boolean isResetVolume = false;
    //显示/隐藏终端
    private boolean isShowCommand = false;

    // 是否显示引导页面
    private boolean isHideGuideLayout;
    // 是否写入过菜单背景
    private boolean isWriterMenuBack;

    // 是否显示左/右侧背景图片
    private boolean mIsBackMenuVisible;
    // 是否在内部存储/Android/data创建文件
    private boolean isCreateFolderForSdcardAndroid;
    // 是否跳过引导页面
    private boolean isJumpGuide;
    // 文本编辑器自动换行
    private boolean isEditorWordWrap = false;

    // 双击终端功能
    private int mDoubleClickFun;

    public boolean isEditorWordWrap() {
        return isEditorWordWrap;
    }

    public void setEditorWordWrap(boolean editorWordWrap) {
        isEditorWordWrap = editorWordWrap;
    }

    public int getDoubleClickFun() {
        return mDoubleClickFun;
    }

    public void setDoubleClickFun(int doubleClickFun) {
        this.mDoubleClickFun = doubleClickFun;
    }

    public boolean isJumpGuide() {
        return isJumpGuide;
    }

    public void setJumpGuide(boolean jumpGuide) {
        isJumpGuide = jumpGuide;
    }

    public boolean isCreateFolderForSdcardAndroid() {
        return isCreateFolderForSdcardAndroid;
    }

    public void setCreateFolderForSdcardAndroid(boolean createFolderForSdcard) {
        isCreateFolderForSdcardAndroid = createFolderForSdcard;
    }

    public boolean isBackMenuVisible() {
        return mIsBackMenuVisible;
    }

    public void setIsBackMenuVisible(boolean isBackMenuVisible) {
        this.mIsBackMenuVisible = isBackMenuVisible;
    }

    public boolean isWriterMenuBack() {
        return isWriterMenuBack;
    }

    public void setWriterMenuBack(boolean writerMenuBack) {
        isWriterMenuBack = writerMenuBack;
    }

    public boolean isHideGuideLayout() {
        return isHideGuideLayout;
    }

    public void setHideGuideLayout(boolean hideGuideLayout) {
        isHideGuideLayout = hideGuideLayout;
    }

    public boolean isShowCommand() {
        return isShowCommand;
    }

    public void setShowCommand(boolean showCommand) {
        isShowCommand = showCommand;
    }

    public boolean isResetVolume() {
        return isResetVolume;
    }

    public void setResetVolume(boolean resetVolume) {
        isResetVolume = resetVolume;
    }

    public boolean isSnowflakeShow() {
        return isSnowflakeShow;
    }

    public void setSnowflakeShow(boolean snowflakeShow) {
        isSnowflakeShow = snowflakeShow;
    }

    public boolean isRainShow() {
        return isRainShow;
    }

    public void setRainShow(boolean rainShow) {
        isRainShow = rainShow;
    }

    //是否显示下雨
    private boolean isRainShow = false;

    public boolean isOutputLOG() {
        return isOutputLOG;
    }

    public void setOutputLOG(boolean outputLOG) {
        isOutputLOG = outputLOG;
    }

    public boolean isOpenDownloadFileServices() {
        return isOpenDownloadFileServices;
    }

    public void setOpenDownloadFileServices(boolean openDownloadFileServices) {
        isOpenDownloadFileServices = openDownloadFileServices;
    }

    public boolean isZtWorkstationEnabled() {
        return isZtWorkstationEnabled;
    }

    public void setZtWorkstationEnabled(boolean ztWorkstationEnabled) {
        isZtWorkstationEnabled = ztWorkstationEnabled;
    }

    public boolean isZtWorkstationAutoStart() {
        return isZtWorkstationAutoStart;
    }

    public void setZtWorkstationAutoStart(boolean ztWorkstationAutoStart) {
        isZtWorkstationAutoStart = ztWorkstationAutoStart;
    }

    public boolean isZtWorkstationTerminalEnabled() {
        return isZtWorkstationTerminalEnabled;
    }

    public void setZtWorkstationTerminalEnabled(boolean ztWorkstationTerminalEnabled) {
        isZtWorkstationTerminalEnabled = ztWorkstationTerminalEnabled;
    }

    public boolean isZtWorkstationCameraEnabled() {
        return isZtWorkstationCameraEnabled;
    }

    public void setZtWorkstationCameraEnabled(boolean ztWorkstationCameraEnabled) {
        isZtWorkstationCameraEnabled = ztWorkstationCameraEnabled;
    }

    public boolean isZtWorkstationFilesEnabled() {
        return isZtWorkstationFilesEnabled;
    }

    public void setZtWorkstationFilesEnabled(boolean ztWorkstationFilesEnabled) {
        isZtWorkstationFilesEnabled = ztWorkstationFilesEnabled;
    }

    public boolean isZtWorkstationPhoneSmsEnabled() {
        return isZtWorkstationPhoneSmsEnabled;
    }

    public void setZtWorkstationPhoneSmsEnabled(boolean ztWorkstationPhoneSmsEnabled) {
        isZtWorkstationPhoneSmsEnabled = ztWorkstationPhoneSmsEnabled;
    }

    public boolean isZtAiDebugEnabled() {
        return isZtAiDebugEnabled;
    }

    public void setZtAiDebugEnabled(boolean ztAiDebugEnabled) {
        isZtAiDebugEnabled = ztAiDebugEnabled;
    }

    public String getZtAiDebugMatchCode() {
        return ztAiDebugMatchCode;
    }

    public void setZtAiDebugMatchCode(String ztAiDebugMatchCode) {
        this.ztAiDebugMatchCode = ztAiDebugMatchCode;
    }

    public String getZtWorkstationAccessCode() {
        return ztWorkstationAccessCode;
    }

    public void setZtWorkstationAccessCode(String ztWorkstationAccessCode) {
        this.ztWorkstationAccessCode = ztWorkstationAccessCode;
    }

    public boolean isZtAiDebugRootEnabled() {
        return isZtAiDebugRootEnabled;
    }

    public void setZtAiDebugRootEnabled(boolean ztAiDebugRootEnabled) {
        isZtAiDebugRootEnabled = ztAiDebugRootEnabled;
    }

    public boolean isInputMethodTriggerClose() {
        return inputMethodTriggerClose;
    }

    public void setInputMethodTriggerClose(boolean inputMethodTriggerClose) {
        this.inputMethodTriggerClose = inputMethodTriggerClose;
    }

    public boolean isStyleTriggerOff() {
        return styleTriggerOff;
    }

    public void setStyleTriggerOff(boolean styleTriggerOff) {
        this.styleTriggerOff = styleTriggerOff;
    }

    public boolean isToolShow() {
        return isToolShow;
    }

    public void setToolShow(boolean toolShow) {
        isToolShow = toolShow;
    }


    public boolean isZtCodeServerLanEnabled() { return isZtCodeServerLanEnabled; }
    public void setZtCodeServerLanEnabled(boolean v) { isZtCodeServerLanEnabled = v; }
    public String getZtCodeServerPassword() { return ztCodeServerPassword; }
    public void setZtCodeServerPassword(String v) { ztCodeServerPassword = v; }
    public boolean isZtTtydLanEnabled() { return isZtTtydLanEnabled; }
    public void setZtTtydLanEnabled(boolean v) { isZtTtydLanEnabled = v; }
    public String getZtTtydPassword() { return ztTtydPassword; }
    public void setZtTtydPassword(String v) { ztTtydPassword = v; }
    public boolean isZtSocketLanEnabled() { return isZtSocketLanEnabled; }
    public void setZtSocketLanEnabled(boolean v) { isZtSocketLanEnabled = v; }
}
