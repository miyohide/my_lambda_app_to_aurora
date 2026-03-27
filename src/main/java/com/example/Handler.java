package com.example;

import com.amazonaws.services.lambda.runtime.Context;
import com.amazonaws.services.lambda.runtime.RequestHandler;
import com.amazonaws.services.lambda.runtime.events.APIGatewayProxyRequestEvent;
import com.amazonaws.services.lambda.runtime.events.APIGatewayProxyResponseEvent;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.logging.Logger;

/**
 * Lambda ハンドラー
 * Aurora PostgreSQL Serverless に IAM 認証で接続し SELECT を実行する
 */
public class Handler implements RequestHandler<APIGatewayProxyRequestEvent, APIGatewayProxyResponseEvent> {

    private static final Logger logger = Logger.getLogger(Handler.class.getName());

    // DB接続は再利用のためクラスレベルで保持（Lambda の実行環境再利用を活用）
    private static final DatabaseClient dbClient = new DatabaseClient();

    @Override
    public APIGatewayProxyResponseEvent handleRequest(APIGatewayProxyRequestEvent event, Context context) {
        logger.info("Lambda invoked. RequestId: " + context.getAwsRequestId());

        try {
            List<Map<String, Object>> rows = dbClient.executeQuery("SELECT version()");
            String body = "{\"result\": " + toJson(rows) + "}";
            return response(200, body);
        } catch (Exception e) {
            logger.severe("DB query failed: " + e.getMessage());
            return response(500, "{\"error\": \"" + e.getMessage() + "\"}");
        }
    }

    private APIGatewayProxyResponseEvent response(int statusCode, String body) {
        return new APIGatewayProxyResponseEvent()
                .withStatusCode(statusCode)
                .withBody(body)
                .withHeaders(Map.of("Content-Type", "application/json"));
    }

    /** 簡易 JSON シリアライズ（外部ライブラリ不要） */
    private String toJson(List<Map<String, Object>> rows) {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < rows.size(); i++) {
            if (i > 0) sb.append(",");
            sb.append("{");
            Map<String, Object> row = rows.get(i);
            int j = 0;
            for (Map.Entry<String, Object> entry : row.entrySet()) {
                if (j++ > 0) sb.append(",");
                sb.append("\"").append(entry.getKey()).append("\":\"")
                  .append(entry.getValue()).append("\"");
            }
            sb.append("}");
        }
        sb.append("]");
        return sb.toString();
    }
}
