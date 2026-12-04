import { Skeleton } from "@/components/ui/Skeleton";
import styles from "./agents.module.css";

export default function AgentsLoading() {
  return (
    <div className={styles.page} aria-busy="true">
      <div className={styles.sections}>
        <Skeleton width="14rem" height="1.875rem" />
        <Skeleton height="8rem" />
        <Skeleton height="12rem" />
      </div>
    </div>
  );
}
