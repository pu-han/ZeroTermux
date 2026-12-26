package com.termux.zerocore.ftp.new_ftp.config;

import com.termux.zerocore.url.FileUrl;

public class FTP_CONFIG {
    public static String USERNAME = "ftp";
    public static String PASSWORD = ""; // generated per-install, see FtpService.getUserAccountList
    public static String PATH =  FileUrl.INSTANCE.getMainFilesUrl();
    public static Boolean WRITABLE =  true;
    public static Long ID =  888888L;
}
