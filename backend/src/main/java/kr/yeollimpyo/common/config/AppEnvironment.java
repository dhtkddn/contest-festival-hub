package kr.yeollimpyo.common.config;

/** 실행 환경. 설정이 없으면 PROD로 본다(견본 데이터·고정 시계가 실수로 운영에 켜지지 않게). */
public enum AppEnvironment {
    LOCAL, STAGING, PROD
}
