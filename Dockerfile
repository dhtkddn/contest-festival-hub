# syntax=docker/dockerfile:1
# 열림표 API 이미지. 웹(정적 파일)도 함께 담는다: 배포 스크립트가 /app/web을 꺼내 Nginx에 물리고,
# API는 같은 index.html로 공유 미리보기를 만든다(ADR-0006, ADR-0026). 한 이미지 = 한 버전.
#
# 만드는 단계(web-build, jar-build)는 만드는 기계의 CPU에서 돈다. 결과물(JS, jar)은 CPU를 가리지 않으므로
# arm64 서버용 이미지도 에뮬레이션 없이 만들 수 있다. 마지막 단계에는 RUN이 없다.

FROM --platform=$BUILDPLATFORM node:24-alpine AS web-build
WORKDIR /src/frontend
COPY frontend/package.json frontend/package-lock.json ./
RUN npm ci
COPY frontend/ ./
# 웹과 백엔드가 함께 쓰는 시험 사례(타입 검사가 읽는다)
COPY shared/ /src/shared/
# 카카오맵 JavaScript 키는 브라우저에 그대로 실리는 값이다(등록한 도메인에서만 동작). 비우면 지도 없이 목록만 나온다.
ARG VITE_KAKAO_MAP_KEY=""
RUN VITE_KAKAO_MAP_KEY="$VITE_KAKAO_MAP_KEY" npm run build

FROM --platform=$BUILDPLATFORM eclipse-temurin:25-jdk AS jar-build
WORKDIR /src/backend
COPY backend/ ./
# 테스트는 CI가 이미 돌렸다. 여기서는 실행 파일만 만든다.
RUN ./gradlew bootJar --no-daemon -x test && cp build/libs/*-SNAPSHOT.jar /app.jar

# 아래 두 단계는 이름으로 바꿔 끼울 수 있다. 이미 만든 결과물이 있으면:
#   docker buildx build --build-context web=frontend/dist --build-context jar=<app.jar가 든 폴더> .
FROM scratch AS web
COPY --from=web-build /src/frontend/dist/ /

FROM scratch AS jar
COPY --from=jar-build /app.jar /app.jar

FROM eclipse-temurin:25-jre
WORKDIR /app
COPY --from=jar /app.jar /app/app.jar
COPY --from=web / /app/web/
ENV APP_WEB_INDEX_HTML=/app/web/index.html \
    TZ=Asia/Seoul \
    JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=65 -XX:+ExitOnOutOfMemoryError"
# root로 돌지 않는다(번호로 지정: 계정을 만드는 RUN이 필요 없다)
USER 10001:10001
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
