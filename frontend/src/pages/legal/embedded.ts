import { createContext } from 'react'

/** 본문이 다른 화면(가입) 안 상자에 들어가 있는지. 들어가 있으면 제목을 한 단계 낮추고 안쪽 주소를 새 창으로 연다. */
export const LegalEmbedded = createContext(false)
