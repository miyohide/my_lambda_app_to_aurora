# Lambda + Aurora PostgreSQL Serverless (IAM認証) Java サンプル

AWS Lambda コンテナイメージとして動作する Java 21 アプリケーション。  
Aurora PostgreSQL Serverless に AWS Advanced JDBC Wrapper + IAM 認証で接続し、SELECT を実行する。

## 前提条件

- Java 21
- Gradle 8.x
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

## セットアップ手順

### 1. Aurora 側の設定

Aurora PostgreSQL で IAM 認証用ユーザーを作成する。

```sql
CREATE USER lambda_user;
GRANT rds_iam TO lambda_user;
```

### 2. Lambda 実行ロールの設定

Lambda 実行ロールに `iam-policy.json` の内容を参考に IAM ポリシーをアタッチする。  
`<REGION>`, `<ACCOUNT_ID>`, `<DB_CLUSTER_RESOURCE_ID>`, `<DB_USER>` を実際の値に置き換えること。

DB クラスターリソース ID の確認:
```bash
aws rds describe-db-clusters --query 'DBClusters[*].[DBClusterIdentifier,DbClusterResourceId]'
```

### 3. ビルド

```bash
./gradlew jar
```

### 4. コンテナイメージのビルドとプッシュ

```bash
# ECR リポジトリ作成（初回のみ）
aws ecr create-repository --repository-name lambda-aurora-java

# ECR ログイン
aws ecr get-login-password --region <REGION> | \
  docker login --username AWS --password-stdin <ACCOUNT_ID>.dkr.ecr.<REGION>.amazonaws.com

# イメージビルド
docker build -t lambda-aurora-java .

# タグ付けとプッシュ
docker tag lambda-aurora-java:latest <ACCOUNT_ID>.dkr.ecr.<REGION>.amazonaws.com/lambda-aurora-java:latest
docker push <ACCOUNT_ID>.dkr.ecr.<REGION>.amazonaws.com/lambda-aurora-java:latest
```

### 5. Lambda 関数の作成

```bash
aws lambda create-function \
  --function-name lambda-aurora-java \
  --package-type Image \
  --code ImageUri=<ACCOUNT_ID>.dkr.ecr.<REGION>.amazonaws.com/lambda-aurora-java:latest \
  --role arn:aws:iam::<ACCOUNT_ID>:role/<LAMBDA_EXECUTION_ROLE> \
  --environment Variables="{
    DB_HOST=<AURORA_CLUSTER_ENDPOINT>,
    DB_NAME=<DATABASE_NAME>,
    DB_USER=lambda_user,
    DB_REGION=<REGION>
  }" \
  --vpc-config SubnetIds=<SUBNET_IDS>,SecurityGroupIds=<SG_IDS> \
  --timeout 30 \
  --memory-size 512
```

> Aurora Serverless は VPC 内にあるため、Lambda も同じ VPC に配置すること。

### 6. 動作確認

```bash
aws lambda invoke \
  --function-name lambda-aurora-java \
  --payload '{}' \
  response.json

cat response.json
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
