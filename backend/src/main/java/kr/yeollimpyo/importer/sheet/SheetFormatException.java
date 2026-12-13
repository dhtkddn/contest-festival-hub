package kr.yeollimpyo.importer.sheet;

/** 시트 값이 약속한 형식이 아닐 때. 추측해서 고치지 않고 멈춘다. */
public class SheetFormatException extends RuntimeException {
    public SheetFormatException(String message) {
        super(message);
    }
}
