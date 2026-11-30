package com.wanfo.bi.datasource;
import java.sql.*;
import java.util.*;

/** Bounded connect/read waits without weakening vendor TLS settings. */
public final class JdbcConnectionSettings {
    private JdbcConnectionSettings(){}
    public static String driver(BiDatasource source) { return MysqlJdbcCompatibility.driver(source); }
    public static String url(BiDatasource source) { return MysqlJdbcCompatibility.url(source); }

    public static String probeFailure(BiDatasource source, Exception error) {
        if (error instanceof MysqlJdbcCompatibility.UnsupportedOptions) return error.getMessage();
        if (error instanceof SQLException sql && "28000".equals(sql.getSQLState())) return "账号或密码错误，或该账号没有连接权限";
        if (error instanceof ClassNotFoundException) return "未安装所选数据库驱动";
        if ("org.mariadb.jdbc.Driver".equals(driver(source))) {
            return "连接失败，请核对数据库地址、端口、账号和 TLS 模式及证书；旧 MySQL 地址未指定 TLS 模式时要求加密";
        }
        return "连接失败，请检查连接地址、端口、数据库名称和访问权限";
    }

    public static Connection openProbe(BiDatasource source) throws SQLException, ClassNotFoundException {
        String driverName = driver(source);
        if (driverName != null && !driverName.isBlank()) Class.forName(driverName);
        String target = url(source);
        if (target != null && (target.startsWith("jdbc:mysql:") || target.startsWith("jdbc:mariadb:"))) {
            // The probe owns its five-second timeout even when stored URL options set a longer wait.
            target = target.replaceAll("(?i)([?&])(connectTimeout|socketTimeout)=[^&]*", "$1");
            target += (target.contains("?") ? "&" : "?") + "connectTimeout=5000&socketTimeout=5000";
        }
        return DriverManager.getConnection(target, properties(source));
    }
    public static Properties properties(BiDatasource source) {
        var p=new Properties();
        if(source.getUsername()!=null)p.setProperty("user",source.getUsername());
        if(source.getPassword()!=null)p.setProperty("password",source.getPassword());
        String type=source.getType()==null?"":source.getType().toLowerCase(Locale.ROOT);
        switch(type){
            case "postgresql","pg"->{p.setProperty("connectTimeout","5");p.setProperty("socketTimeout","60");}
            case "sqlserver","mssql"->{p.setProperty("loginTimeout","5");p.setProperty("socketTimeout","60000");}
            case "oracle"->{p.setProperty("oracle.net.CONNECT_TIMEOUT","5000");p.setProperty("oracle.jdbc.ReadTimeout","60000");}
            case "clickhouse","ck"->{p.setProperty("connection_timeout","5000");p.setProperty("socket_timeout","60000");}
            case "mysql","mariadb","doris","starrocks","tidb"->{
                p.setProperty("connectTimeout","5000");p.setProperty("socketTimeout","60000");
                // MySQL Connector/J leaves REMARKS empty unless these are set. Comments stay uncertified source notes.
                p.setProperty("remarks","true");p.setProperty("useInformationSchema","true");
            }
            default->{ }
        }
        return p;
    }
    public static Connection open(BiDatasource source)throws SQLException {
        return DriverManager.getConnection(url(source),properties(source));
    }
}
