/** 서비스를 운영하는 사람과 문의 받을 곳. 이용약관과 개인정보 처리방침이 이 값을 쓴다. */
export const OPERATOR = {
  // 개인 이름은 싣지 않는다(사용자 결정 2026-12-16). 법이 이름 대신 담당 부서 이름과 연락처를 적는 것도 허용한다
  name: '열림표 운영자',
  // 문의 전용 주소(운영자의 개인 주소를 쓰지 않는다)
  email: 'yeollimpyo.help@gmail.com',
} as const

/** 약관과 처리방침의 시행일 */
export const LEGAL_EFFECTIVE_DATE = '2026년 12월 17일'
