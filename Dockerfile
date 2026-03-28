# ================================
# Stage 1: ビルドステージ
# ================================
FROM amazoncorretto:21-al2023-jdk AS builder

WORKDIR /app

# 依存関係のキャッシュを活かすため、先にビルドスクリプトだけコピー
COPY settings.gradle build.gradle gradlew ./
COPY gradle ./gradle

# xargs インストール用s
RUN dnf install -y findutils
# 依存関係を事前にダウンロード（ソースが変わっても再利用される）
RUN ./gradlew dependencies --no-daemon

# ソースコードをコピーしてビルド
COPY src ./src
RUN ./gradlew jar --no-daemon

# ================================
# Stage 2: Lambda 実行ステージ
# ================================
FROM public.ecr.aws/lambda/java:21

# ビルドステージで生成した fat JAR のみをコピー
COPY --from=builder /app/build/libs/lambda-aurora-java-1.0.0.jar ${LAMBDA_TASK_ROOT}/lib/

# Lambda ハンドラーを指定 (クラス名::メソッド名)
CMD ["com.example.Handler::handleRequest"]
