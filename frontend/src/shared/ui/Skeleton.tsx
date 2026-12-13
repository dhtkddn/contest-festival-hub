import styles from './Skeleton.module.css'

/** 불러오는 중 뼈대. 화면 낭독기에는 label 한 번만 읽힌다. */
export function Skeleton({ width = '100%', height = 16 }: { width?: number | string; height?: number }) {
  return <span className={styles.bar} style={{ width, height }} aria-hidden="true" />
}
