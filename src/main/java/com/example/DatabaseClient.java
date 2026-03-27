package com.example;

import software.amazon.jdbc.Driver;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.logging.Logger;

/**
 * Aurora PostgreSQL Serverless への接続クライアント
 *
 * 接続設定は環境変数から取得:
 *   DB_HOST    - Aurora クラスターエンドポイント (例: xxx.cluster-yyy.ap-northeast-1.rds.amazonaws.com)
 *   DB_PORT    - ポート番号 (デフォルト: 5432)
 *   DB_NAME    - データベース名
 *   DB_USER    - IAM 認証用 DB ユーザー名
 *   DB_REGION  - AWS リージョン (例: ap-northeast-1)
 */
public class DatabaseClient {

    private static final Logger logger = Logger.getLogger(DatabaseClient.class.getName());

    private static final String DB_HOST   = System.getenv("DB_HOST");
    private static final String DB_PORT   = getEnvOrDefault("DB_PORT", "5432");
    private static final String DB_NAME   = System.getenv("DB_NAME");
    private static final String DB_USER   = System.getenv("DB_USER");
    private static final String DB_REGION = System.getenv("DB_REGION");

    static {
        // AWS Advanced JDBC Wrapper ドライバーを登録
        try {
            Class.forName("software.amazon.jdbc.Driver");
            logger.info("AWS Advanced JDBC Wrapper Driver registered.");
        } catch (ClassNotFoundException e) {
            throw new RuntimeException("AWS Advanced JDBC Wrapper Driver not found", e);
        }
    }

    /**
     * SELECT クエリを実行し、結果を List<Map> で返す
     *
     * @param sql 実行する SELECT 文
     * @return 各行を Map<カラム名, 値> で表したリスト
     */
    public List<Map<String, Object>> executeQuery(String sql) throws SQLException {
        // IAM 認証トークンは AWS Advanced JDBC Wrapper の iam プラグインが自動生成・更新する
        // そのため password は空文字で問題ない
        String url = buildJdbcUrl();
        Properties props = buildConnectionProperties();

        logger.info("Connecting to: " + DB_HOST);

        try (Connection conn = DriverManager.getConnection(url, props);
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(sql)) {

            return mapResultSet(rs);
        }
    }

    /**
     * AWS Advanced JDBC Wrapper の接続 URL を構築する
     * jdbc:aws-wrapper:postgresql:// プレフィックスを使用
     */
    private String buildJdbcUrl() {
        return String.format(
            "jdbc:aws-wrapper:postgresql://%s:%s/%s",
            DB_HOST, DB_PORT, DB_NAME
        );
    }

    /**
     * 接続プロパティを構築する
     * wrapperPlugins=iam を指定することで IAM 認証プラグインが有効になる
     */
    private Properties buildConnectionProperties() {
        Properties props = new Properties();
        props.setProperty("user", DB_USER);
        // IAM プラグインが自動でトークンを password として設定するため空文字を渡す
        props.setProperty("password", "");

        // AWS Advanced JDBC Wrapper: IAM 認証プラグインを有効化
        props.setProperty("wrapperPlugins", "iam");

        // IAM トークン生成に使用するリージョン
        props.setProperty("iamRegion", DB_REGION);

        // SSL 必須 (IAM 認証は SSL/TLS が必要)
        props.setProperty("ssl", "true");
        props.setProperty("sslmode", "require");

        // Aurora Serverless の接続タイムアウト設定
        props.setProperty("connectTimeout", "10");
        props.setProperty("socketTimeout", "30");

        return props;
    }

    /** ResultSet を List<Map<String, Object>> に変換する */
    private List<Map<String, Object>> mapResultSet(ResultSet rs) throws SQLException {
        ResultSetMetaData meta = rs.getMetaData();
        int columnCount = meta.getColumnCount();
        List<Map<String, Object>> rows = new ArrayList<>();

        while (rs.next()) {
            Map<String, Object> row = new LinkedHashMap<>();
            for (int i = 1; i <= columnCount; i++) {
                row.put(meta.getColumnName(i), rs.getObject(i));
            }
            rows.add(row);
        }
        return rows;
    }

    private static String getEnvOrDefault(String key, String defaultValue) {
        String value = System.getenv(key);
        return (value != null && !value.isBlank()) ? value : defaultValue;
    }
}
