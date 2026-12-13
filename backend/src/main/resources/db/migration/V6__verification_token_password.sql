-- 인증 메일마다 그 가입 요청의 비밀번호 해시를 함께 둔다(ADR-0020 15번).
-- 인증 전 회원 행의 비밀번호는 믿지 않고, 눌린 메일에 딸린 비밀번호를 인증 순간에 적용한다.
ALTER TABLE member_token
    ADD COLUMN pending_password_hash VARCHAR(200) NULL COMMENT 'EMAIL_VERIFY만. 인증되면 이 값이 회원의 비밀번호가 된다';
