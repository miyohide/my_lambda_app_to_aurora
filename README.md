# Lambda + Aurora PostgreSQL Serverless (IAM認証) Java サンプル

AWS Lambda コンテナイメージとして動作する Java 21 アプリケーション。  
Aurora PostgreSQL Serverless に AWS Advanced JDBC Wrapper + IAM 認証で接続し、SELECT を実行する。

## 前提条件

- Java 21
- Gradle 9.x
- Docker
- AWS CLI（設定済み）
- Aurora PostgreSQL Serverless クラスター（IAM 認証有効）

## プロジェクト構成

```
.
├── build.gradle          # Gradle ビルド設定
├── settings.gradle
├── Dockerfile            # Lambda コンテナイメージ定義
├── iam-policy.json       # Lambda 実行ロールに付与する IAM ポリシー例
└── src/main/java/com/example/
    ├── Handler.java       # Lambda ハンドラー
    └── DatabaseClient.java # Aurora 接続・クエリ実行
```

## 環境変数一覧

| 変数名      | 説明                                      | 例                                                    |
|------------|------------------------------------------|------------------------------------------------------|
| DB_HOST    | Aurora クラスターエンドポイント              | `xxx.cluster-yyy.ap-northeast-1.rds.amazonaws.com`   |
| DB_PORT    | ポート番号（デフォルト: 5432）               | `5432`                                               |
| DB_NAME    | データベース名                              | `mydb`                                               |
| DB_USER    | IAM 認証用 DB ユーザー名                    | `lambda_user`                                        |
| DB_REGION  | AWS リージョン                             | `ap-northeast-1`                                     |

## IAM 認証の仕組み

1. Lambda 実行ロールの IAM 認証情報を AWS SDK が自動取得
2. AWS Advanced JDBC Wrapper の `iam` プラグインが RDS 認証トークン（有効期限 15 分）を自動生成
3. トークンをパスワードとして Aurora に接続（SSL/TLS 必須）
4. トークンはドライバー内部でキャッシュされ、期限切れ前に自動更新される

## 注意事項

- Aurora Serverless v2 は VPC 内からのみアクセス可能。Lambda を同じ VPC に配置すること。
- Lambda の実行ロールに `rds-db:connect` 権限が必要。
- IAM 認証は SSL/TLS が必須。接続プロパティで `sslmode=require` を設定済み。
- コールドスタート時の接続遅延を抑えるため、`DatabaseClient` はクラスレベルで保持している。
