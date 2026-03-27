# AWS 提供の Java 21 Lambda ベースイメージを使用
FROM public.ecr.aws/lambda/java:21

# Gradle でビルドした fat JAR をコピー
COPY build/libs/lambda-aurora-java-1.0.0.jar ${LAMBDA_TASK_ROOT}/lib/

# Lambda ハンドラーを指定 (クラス名::メソッド名)
CMD ["com.example.Handler::handleRequest"]
