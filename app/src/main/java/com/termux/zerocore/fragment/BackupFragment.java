package com.termux.zerocore.fragment;

import android.app.AlertDialog;
import android.content.DialogInterface;
import android.graphics.Color;
import android.os.Environment;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.util.Log;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;


import com.example.xh_lib.utils.UUtils;
import com.termux.R;
import com.termux.app.TermuxActivity;
import com.termux.app.TermuxApplication;
import com.termux.app.TermuxInstaller;
import com.termux.zerocore.activity.BackNewActivity;
import com.termux.zerocore.dialog.MyDialog;
import com.termux.zerocore.dialog.YesNoDialog;
import com.termux.shared.termux.TermuxConstants;
import com.termux.shared.termux.shell.TermuxShellUtils;
import com.termux.shared.termux.shell.command.environment.TermuxShellEnvironment;
import com.termux.zerocore.utils.QZHFUtils;


import java.io.BufferedInputStream;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.text.SimpleDateFormat;
import java.util.Date;




public class BackupFragment extends BaseFragment implements View.OnClickListener {


    private LinearLayout boom;
    private TextView title;
    private TextView mStartBackup;

    private File mFileHomeFiles = new File("/data/data/com.termux/files/");
    private File mFileHome = new File("/data/data/com.termux/busybox");
    private File mFileHomeStatic = new File("/data/data/com.termux/busybox_static");
    private File mFileSupport = new File("/data/data/com.termux/files/support");
    private File mFileSupportSh = new File("/data/data/com.termux/files/support/extractFilesystem.sh");
    private File mFileHomeFilesGz;
    private File mFileHomeFilesGzHome;

    private SimpleDateFormat simpleDateFormat = new SimpleDateFormat("yyyy_MM_dd_HH_mm_ss");

    @Override
    public View getFragmentView() {
        return View.inflate(getContext(), R.layout.fragment_backup_k, null);
    }

    @Override
    public void initFragmentView(View mView) {
        mFileHomeFilesGz = com.termux.zerocore.utils.XinhaoStoragePath.getDataDir(getContext());
        mFileHomeFilesGzHome = mFileHomeFilesGz;

        if (!mFileHomeFilesGzHome.exists()) {

            boolean mkdirs = mFileHomeFilesGzHome.mkdirs();

            if (!mkdirs) {
                Toast.makeText(getContext(), UUtils.getString(R.string.你没有SD卡权限), Toast.LENGTH_SHORT).show();
            }

        }

        boom = (LinearLayout) findViewById(R.id.boom);
        title = (TextView) findViewById(R.id.title);
        mStartBackup = (TextView) findViewById(R.id.start_backup);
        boom.setOnClickListener(this);
    }

    @Override
    public void onClick(View v) {
        if (v.getId() == R.id.boom) {
            boom.setVisibility(View.GONE);
            mStartBackup.setText(UUtils.getString(R.string.开始备份));
            if (!mFileHomeFilesGzHome.exists()) {
                boolean mkdirs = mFileHomeFilesGzHome.mkdirs();
                if (!mkdirs) {
                    Toast.makeText(getContext(), UUtils.getString(R.string.你没有SD卡权限), Toast.LENGTH_SHORT).show();
                    return;
                }
            }
            if (!mFileHomeFilesGzHome.exists()) {
                boolean mkdirs = mFileHomeFilesGzHome.mkdirs();
                if (!mkdirs) {
                    Toast.makeText(getContext(), UUtils.getString(R.string.你没有SD卡权限), Toast.LENGTH_SHORT).show();
                    return;
                }
            }
            YesNoDialog yesNoDialog = new YesNoDialog(getActivity());
            yesNoDialog.getTitleTv().setText(UUtils.getString(R.string.提示));
            yesNoDialog.getMsgTv().setText(UUtils.getString(R.string.确定开始));
            yesNoDialog.getYesTv().setText(UUtils.getString(R.string.默认备份));
            yesNoDialog.getYesTv().setVisibility(View.GONE);
            yesNoDialog.setCancelable(true);
            yesNoDialog.getNoTv().setText(UUtils.getString(R.string.开始备份));
            yesNoDialog.getNoTv().setOnClickListener(v2 -> {
                yesNoDialog.dismiss();
                if (!(new File("/data/data/com.termux/files/home/storage").exists())){
                    Toast.makeText(UUtils.getContext(), UUtils.getString(R.string.没有找到目录), Toast.LENGTH_SHORT).show();
                    UUtils.getHandler().post(() -> {
                        com.termux.zerocore.utils.SingletonCommunicationUtils.getInstance().getmSingletonCommunicationListener().sendTextToTerminal(UUtils.getString(R.string.这块直接输入回车即可));
                        com.termux.zerocore.utils.SingletonCommunicationUtils.getInstance().getmSingletonCommunicationListener().sendTextToTerminal("termux-setup-storage ");
                        getActivity().finish();
                    });
                    return;
                }

                MyDialog myDialog = new MyDialog(getActivity());
                myDialog.getDialog_title().setText(UUtils.getString(R.string.强制备份));
                myDialog.getDialog_pro_prog().setVisibility(View.VISIBLE);
                myDialog.getDialog_pro().setVisibility(View.VISIBLE);
                myDialog.getDialog_pro_prog().setMax(100);
                myDialog.show();
                yesNoDialog.setCancelable(true);
                BackNewActivity.mIsRun = true;
                new QZHFUtils().main(myDialog,simpleDateFormat.format(new Date()) + ".tar.gz",BackupFragment.this);
            });

            yesNoDialog.show();

            yesNoDialog.getYesTv().setOnClickListener(v1 -> {
                Toast.makeText(getContext(), UUtils.getString(R.string.开始), Toast.LENGTH_SHORT).show();

                yesNoDialog.dismiss();
                // Backup with the bootstrap tar through the unified exec
                // resolver. The old path copied busybox from assets that do
                // not exist in this repo and exec'd it from a bare shell
                // (no interceptor, W^X-denied), then reported success
                // regardless of the result.
                new Thread(() -> {
                    int exitCode = -1;
                    String archivePath = mFileHomeFilesGz.getAbsolutePath() + "/"
                        + simpleDateFormat.format(new Date()) + ".tar.gz";
                    try {
                        String tarPath = TermuxConstants.TERMUX_BIN_PREFIX_DIR_PATH + "/tar";
                        String[] command = TermuxShellUtils.setupShellCommandArguments(
                            tarPath, new String[]{"-zcvf", archivePath, mFileHomeFiles.getAbsolutePath()});
                        ProcessBuilder processBuilder = new ProcessBuilder(command);
                        processBuilder.redirectErrorStream(true);
                        if (getContext() != null) {
                            processBuilder.environment().putAll(
                                new TermuxShellEnvironment().getEnvironment(getContext(), false));
                        }
                        Process process = processBuilder.start();
                        try (BufferedReader reader = new BufferedReader(
                                new java.io.InputStreamReader(process.getInputStream()))) {
                            String line;
                            while ((line = reader.readLine()) != null) {
                                final String buf = line;
                                UUtils.getHandler().post(() -> {
                                    SpannableString spannableString = new SpannableString(
                                        UUtils.getString(R.string.不要说备份着闪退之类的) + buf);
                                    spannableString.setSpan(new ForegroundColorSpan(Color.RED), 0, 38,
                                        Spanned.SPAN_INCLUSIVE_EXCLUSIVE);
                                    if (title != null) title.setText(spannableString);
                                });
                            }
                        }
                        exitCode = process.waitFor();
                    } catch (Exception e) {
                        Log.e("XINHAO_CMD", "backup tar failed", e);
                    }
                    final boolean success = exitCode == 0 && new File(archivePath).length() > 0;
                    UUtils.getHandler().post(() -> {
                        boom.setVisibility(View.VISIBLE);
                        if (mStartBackup != null) {
                            mStartBackup.setText(success
                                ? UUtils.getString(R.string.备份完成)
                                : UUtils.getString(R.string.备份失败));
                        }
                        AlertDialog.Builder ab = new AlertDialog.Builder(getContext());
                        ab.setTitle(success
                            ? UUtils.getString(R.string.备份完成)
                            : UUtils.getString(R.string.备份失败));
                        ab.setCancelable(false);
                        ab.setMessage(success
                            ? UUtils.getString(R.string.已成功备份已成功备份)
                            : archivePath);
                        ab.setNegativeButton(UUtils.getString(R.string.我知道了),
                            (dialog, which) -> getActivity().finish());
                        if (title != null) title.setText(UUtils.getString(R.string.按钮一开始启动您的备份));
                        ab.show();
                    });
                }).start();
            });

        }
    }

    //写出文件
    private void writerFile(String name, File mFile) {

        try {
            InputStream open = getContext().getAssets().open(name);

            int len = 0;

            if (!mFile.exists()) {
                mFile.createNewFile();
            }

            FileOutputStream fileOutputStream = new FileOutputStream(mFile);

            while ((len = open.read()) != -1) {
                fileOutputStream.write(len);
            }

            fileOutputStream.flush();
            open.close();
            fileOutputStream.close();
        } catch (Exception e) {

        }

    }

    private void writerFile(String name, File mFile, int size) {

        try {
            InputStream open = getContext().getAssets().open(name);

            int len = 0;

            byte[] b = new byte[size];

            if (!mFile.exists()) {
                mFile.createNewFile();
            }

            FileOutputStream fileOutputStream = new FileOutputStream(mFile);

            while ((len = open.read(b)) != -1) {
                fileOutputStream.write(b, 0, len);
            }

            fileOutputStream.flush();
            open.close();
            fileOutputStream.close();
        } catch (Exception e) {

        }

    }


}
