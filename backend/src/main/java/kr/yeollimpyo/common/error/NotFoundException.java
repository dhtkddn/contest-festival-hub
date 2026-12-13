package kr.yeollimpyo.common.error;

/** 찾는 대상이 없거나 숨겨졌을 때(404). 숨김 여부는 밖으로 드러내지 않는다. */
public class NotFoundException extends RuntimeException {
    public NotFoundException(String message) {
        super(message);
    }
}
