package com.termux.zerocore.config.ztcommand;

import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.IBinder;
import android.text.TextUtils;
import android.util.Log;

import androidx.localbroadcastmanager.content.LocalBroadcastManager;

import com.example.xh_lib.utils.UUtils;
import com.termux.R;
import com.termux.zerocore.config.ztcommand.config.HelpConfig;
import com.termux.zerocore.config.ztcommand.config.ZTConfig;
import com.zp.z_file.util.LogUtils;

import java.io.*;
import java.net.*;
import java.util.concurrent.*;

public class ZTSocketService extends Service {
    private static final String TAG = "AndroidSocketService";
    public static final String ZT_COMMAND_ACTIVITY_ACTION = "zt_command_activity";
    public static final String ZT_COMMAND_SERVICES_ACTION = "zt_command_services";
    private static final int JAVA_PORT = 19951;

    private ServerSocket serverSocket;
    private ExecutorService executor;
    private volatile boolean isRunning = true;
    private final java.util.Set<Socket> activeSockets = ConcurrentHashMap.newKeySet();
    private boolean receiverRegistered = false;
    private LocalBroadcastManager localBroadcastManager;

    @Override
    public void onCreate() {
        super.onCreate();
        LogUtils.d(TAG, "ZT服务创建");
        localBroadcastManager = LocalBroadcastManager.getInstance(this);
        // Generate the token before any client/script reads it: previously
        // it was only created while handling the first connection, so the
        // zt script's first run always read an empty token and got
        // "unauthorized".
        ensureToken();
        startSocketService();
    }

    private void sendMessageToActivity(String message) {
        Intent intent = new Intent(ZT_COMMAND_ACTIVITY_ACTION);
        intent.putExtra("message", message);
        localBroadcastManager.sendBroadcast(intent);
    }


    // 接收来自 Activity 的消息
    private BroadcastReceiver messageReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            String message = intent.getStringExtra("message");
            // 处理来自 Activity 的消息
        }
    };

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        // 注册接收器 (once; onStartCommand may be called repeatedly)
        if (!receiverRegistered) {
            IntentFilter filter = new IntentFilter(ZT_COMMAND_SERVICES_ACTION);
            localBroadcastManager.registerReceiver(messageReceiver, filter);
            receiverRegistered = true;
        }

        return START_STICKY;
    }

    private volatile String cachedToken;

    private String ensureToken() {
        if (cachedToken != null) return cachedToken;
        try {
            java.io.File dir = new java.io.File(getFilesDir(), "home/.zerotermux");
            if (!dir.exists()) dir.mkdirs();
            java.io.File tokenFile = new java.io.File(dir, "zt-token");
            if (tokenFile.exists()) {
                cachedToken = new String(java.nio.file.Files.readAllBytes(tokenFile.toPath()),
                        java.nio.charset.StandardCharsets.UTF_8).trim();
                if (!cachedToken.isEmpty()) return cachedToken;
            }
            byte[] raw = new byte[16];
            new java.security.SecureRandom().nextBytes(raw);
            StringBuilder sb = new StringBuilder();
            for (byte b : raw) sb.append(String.format("%02x", b));
            cachedToken = sb.toString();
            java.nio.file.Files.write(tokenFile.toPath(),
                    cachedToken.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            try { android.system.Os.chmod(tokenFile.getAbsolutePath(), 0600); } catch (Exception ignored) { }
            return cachedToken;
        } catch (Exception e) {
            LogUtils.e(TAG, "zt token init failed " + e);
            return null;
        }
    }

    private void startSocketService() {
        new Thread(() -> {
            try {
                // Default loopback; LAN bind only when the user enabled it
                // in the permission centre. The per-install token check
                // below applies either way.
                boolean lan = com.termux.zerocore.ftp.utils.UserSetManage.Companion.get()
                        .getZTUserBean().isZtSocketLanEnabled();
                serverSocket = lan
                        ? new ServerSocket(JAVA_PORT, 50)
                        : new ServerSocket(JAVA_PORT, 50, InetAddress.getLoopbackAddress());
                executor = Executors.newFixedThreadPool(5);
                LogUtils.d(TAG, "Java Socket服务已启动，端口: " + JAVA_PORT);

                while (isRunning) {
                    Socket clientSocket = serverSocket.accept();
                    activeSockets.add(clientSocket);
                    executor.execute(new ClientHandler(clientSocket));
                }
            } catch (IOException e) {
                e.printStackTrace();
                LogUtils.e(TAG, "服务启动失败 " + e);
            }
        }).start();
    }

     public class ClientHandler implements Runnable {
        private Socket mClientSocket;
         private BufferedReader mIn;
         private PrintWriter mOut;
         private volatile boolean waitingForDialog = false;
        public ClientHandler(Socket socket) {
            this.mClientSocket = socket;
        }

        @Override
        public void run() {
            try {
                // Idle clients must not pin one of the 5 handler threads.
                mClientSocket.setSoTimeout(120_000);
                mIn = new BufferedReader(new InputStreamReader(mClientSocket.getInputStream()));
                mOut = new PrintWriter(mClientSocket.getOutputStream(), true);
                String command = mIn.readLine();
                // Require per-install token (zt script reads it from
                // $HOME/.zerotermux/zt-token, mode 0600). Loopback alone is
                // not enough: any local app could connect.
                String token = ensureToken();
                if (command == null || token == null || !command.startsWith(token + " ")) {
                    mOut.println(getJson(1, "unauthorized", ""));
                    return;
                }
                command = command.substring(token.length() + 1);
                LogUtils.d(TAG, "收到命令: " + command);
                String result = processCommand(command);
                if (TextUtils.isEmpty(result)) {
                    waitingForDialog = true;
                } else {
                    waitingForDialog = false;
                    mOut.println(result);
                }
                LogUtils.d(TAG, "返回结果: " + result);
               if (waitingForDialog) {
                   // Reclaim the connection if the dialog never answers.
                   new Thread(() -> {
                       try { Thread.sleep(600_000); } catch (InterruptedException ignored) { return; }
                       if (waitingForDialog && !mClientSocket.isClosed()) {
                           try {
                               if (mOut != null) mOut.println(getJson(1, UUtils.getString(R.string.zt_command_timeout), ""));
                           } catch (Exception ignored) { }
                           waitingForDialog = false;
                           try { mClientSocket.close(); } catch (IOException ignored) { }
                           activeSockets.remove(mClientSocket);
                       }
                   }).start();
               }
               /* // 方式无限等待，设置超时
                UUtils.runOnThread(() -> {
                    try {
                        Thread.sleep(600000);
                    } catch (InterruptedException e) {
                        e.printStackTrace();
                    }
                    if (!mClientSocket.isClosed()) {
                        mOut.println(getJson(1, UUtils.getString(R.string.zt_command_timeout), ""));
                        try {
                            if (!waitingForDialog) { // 如果不是等待对话框状态，才关闭连接
                                mClientSocket.close();
                            }
                        } catch (IOException e) {
                            e.printStackTrace();
                        }
                    }
                });*/
            } catch (IOException e) {
                e.printStackTrace();
                LogUtils.e(TAG, "处理客户端请求失败" + e);
            } finally {
                try {
                    if (!waitingForDialog) { // 如果不是等待对话框状态，才关闭连接
                        mClientSocket.close();
                        activeSockets.remove(mClientSocket);
                    }
                } catch (IOException e) {
                    e.printStackTrace();
                }
            }
        }

         public void sendSocketMessage(String result) {
             if (mOut != null && !mClientSocket.isClosed()) {
                 mOut.println(result);
                 mOut.flush();
                 Log.i(TAG, "发送对话框响应: " + result);
                 // 发送完成后可以关闭连接
                 waitingForDialog = false;
                 try {
                     mClientSocket.close();
                 } catch (IOException e) {
                     e.printStackTrace();
                 }
             }
         }

         public void sendMessageToActivity(String message) {
             Intent intent = new Intent(ZT_COMMAND_ACTIVITY_ACTION);
             intent.putExtra("message", message);
             localBroadcastManager.sendBroadcast(intent);
         }

        private String processCommand(String command) {
            try {
                // 如果什么命令都没有则返回帮助
                if (TextUtils.isEmpty(command)) {
                    return new HelpConfig().getCommand(getApplicationContext(), command);
                }
                // 判断是否是 多段命令
                // 示例： xxx yyy 例如: toast hello
                String[] commands = command.trim().split(" ");
                if (commands.length >= 2) {
                    String result = askConfig(command, commands[0]);
                    if (TextUtils.isEmpty(result)) {
                        getZTConfig(command, commands[0]).sendSocketMessage(this, getApplicationContext());
                    }
                    return result;
                }
                // 转发到termux页面
                if (isForWard(command, null)) {
                    sendMessageToActivity(command);
                    return getOkJson();
                }
                String result = askConfig(command, null);
                if (TextUtils.isEmpty(result)) {
                    getZTConfig(command, null).sendSocketMessage(this, getApplicationContext());
                }
                return result;
            } catch (Exception e) {
                e.printStackTrace();
                return getJson(1, e.toString(), "");
            }
        }
    }

    /**
     *  请求对应的config ID
     *  注意：需要在 ZTKeyConstants 定义 ID
     *  需要在此处链接你的config: ZTCommandConfigStore
     * @param command 用户直接输入的命令行
     * @param commandID 有些命令行是 xx yy，示例：toast hello 这种格式的，传入的时候只需要传入 xx即可,
     *                  如果是单一的命令，看个人情况是否传递，此参数会传递到
     *                  你的 config -> public String getCommand(Context context, String command)
     * @return 返回自定义CONFIG的执行结果
     */
    private String askConfig(String command, String commandID) {
        return getZTConfig(command, commandID).getCommand(getApplicationContext(), command);
    }

    private ZTConfig getZTConfig(String command, String commandID) {
        return ZTCommandConfigStore.getConfig(TextUtils.isEmpty(commandID) ? command : commandID);
    }

    // 是否需要转发到 TermuxActivity 页面
    private boolean isForWard(String command, String commandID) {
        return ZTCommandConfigStore.getConfig(TextUtils.isEmpty(commandID) ? command : commandID).isForWard();
    }

    private String getJson(int code, String message, String title) {
        return "{\"message\": \"" + message + "\",\"code\": " + code + ",\"title\": \"" + title + "\"}";
    }

    private String getOkJson() {
        return getJson(0, UUtils.getString(R.string.成功), "");
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        isRunning = false;
        try {
            if (serverSocket != null) serverSocket.close();
            for (Socket socket : activeSockets) {
                try { socket.close(); } catch (IOException ignored) { }
            }
            activeSockets.clear();
            if (executor != null) executor.shutdownNow();
        } catch (IOException e) {
            e.printStackTrace();
            LogUtils.e(TAG, "关闭服务失败" + e);
        }
        if (receiverRegistered) {
            localBroadcastManager.unregisterReceiver(messageReceiver);
            receiverRegistered = false;
        }
        LogUtils.d(TAG, "服务已销毁");
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
