import { Skeleton } from "@/components/ui/Skeleton";
import styles from "./home.module.css";

export default function HomeLoading() {
  return (
    <div className={styles.page} aria-busy="true">
      <div className={styles.hero}>
        <Skeleton width="16rem" height="2.8125rem" />
        <Skeleton width="min(20rem, 100%)" height="1.5rem" />
        <Skeleton width="10rem" height="2.25rem" />
      </div>
      <div className={styles.toolbar}>
        <Skeleton width="8rem" height="1.25rem" />
        <Skeleton width="16rem" height="1.75rem" />
      </div>
      <div className={styles.cards}>
        {Array.from({ length: 3 }, (_, index) => (
          <Skeleton key={index} height="9.5rem" />
        ))}
      </div>
    </div>
  );
}
