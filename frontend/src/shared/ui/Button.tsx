import type { AnchorHTMLAttributes, ButtonHTMLAttributes } from 'react'
import styles from './Button.module.css'

type Variant = 'primary' | 'secondary' | 'text'

function cls(variant: Variant, block: boolean, extra?: string) {
  return [styles.button, styles[variant], block ? styles.block : '', extra ?? ''].filter(Boolean).join(' ')
}

export function Button({
  variant = 'secondary',
  block = false,
  className,
  type = 'button',
  ...rest
}: ButtonHTMLAttributes<HTMLButtonElement> & { variant?: Variant; block?: boolean }) {
  return <button type={type} className={cls(variant, block, className)} {...rest} />
}

/** 바깥 사이트로 가는 버튼 모양 링크. 새 창으로 열고 opener를 끊는다. */
export function ExternalButton({
  variant = 'primary',
  block = false,
  className,
  ...rest
}: AnchorHTMLAttributes<HTMLAnchorElement> & { variant?: Variant; block?: boolean }) {
  return <a target="_blank" rel="noopener noreferrer" className={cls(variant, block, className)} {...rest} />
}
