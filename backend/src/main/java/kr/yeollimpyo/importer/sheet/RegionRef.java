package kr.yeollimpyo.importer.sheet;

/** region 테이블 한 행 중 매칭에 필요한 부분. formerNames는 쉼표 구분. */
public record RegionRef(String code, String parentCode, String name, String shortName, String formerNames) {}
