import { Skeleton } from "@/components/ui/Skeleton";
import styles from "./docs.module.css";

export default function DocsLoading() {
  return (
    <div className={styles.page} aria-busy="true">
      <div className={styles.header}>
        <Skeleton width="14rem" height="1.875rem" />
        <Skeleton width="min(24rem, 100%)" height="1.3125rem" />
      </div>
      <div className={styles.layout}>
        <Skeleton height="14rem" />
        <div className={styles.topics}>
          <Skeleton height="12rem" />
          <Skeleton height="12rem" />
        </div>
      </div>
    </div>
  );
}
