import {useLocale} from "@/i18n/provider";
import { useState } from "react";
import { Link } from "react-router-dom";
import { useApi } from "@/hooks/data";
import {
  PageHeading,
  Card,
  Badge,
  Empty,
  Loading,
  ErrorPanel,
} from "@/components/common";
import { ActionForm } from "@/components/forms";
import { Button } from "@/components/ui/button";
import { params } from "@/api/client";
import { date } from "@/utils/format";
import { useSession, finance } from "@/features/auth/session";
import type { Entity } from "@/types/api";
export function NotificationsPage() {
  const {t}=useLocale();
  const { user } = useSession();
  const [unread, setUnread] = useState(false);
  const [page, setPage] = useState(0);
  const q = useApi<Entity>(
    "/notifications" + params({ unread, page, size: 20 }),
  );
  const list = Array.isArray(q.data?.items) ? (q.data.items as Entity[]) : [];
  return (
    <>
      <PageHeading
        title="Notifications"
        description="Persisted operational and billing alerts. No artificial production notifications are generated."
      />
      <Card>
        <div className="filters">
          <label className="checkbox">
            <input
              type="checkbox"
              checked={unread}
              onChange={(e) => {
                setUnread(e.target.checked);
                setPage(0);
              }}
            />
            Unread only
          </label>
          <Badge value={`${q.data?.unreadCount ?? "—"} unread`} />
        </div>
        {q.isLoading ? (
          <Loading />
        ) : q.error ? (
          <ErrorPanel error={q.error} />
        ) : !list.length ? (
          <Empty />
        ) : (
          <div className="notification-list">
            {list.map((n) => (
              <article
                className={!n.read_at ? "unread" : ""}
                key={String(n.id)}
              >
                <div>
                  <div className="actions">
                    <Badge value={n.event} />
                    <time>{date(n.created_at)}</time>
                  </div>
                  <h3>{t(String(n.message))}</h3>
                  {String(n.event).startsWith("BOOKING_") && !!n.entity_id ? <Link className="text-link" to={`/my-requests?record=${n.entity_id}`}>{t("Storage Application")}</Link> : !!n.batch_id && (
                    <Link
                      className="text-link"
                      to={`/quality?batch=${n.batch_id}`}
                    >
                      Open inventory assessment →
                    </Link>
                  )}
                  {n.kind === "BILLING" && finance(user!.role) && (
                    <Link
                      className="text-link"
                      to={`/billing?record=${n.entity_id}`}
                    >
                      Open invoice →
                    </Link>
                  )}
                </div>
                {!n.read_at ? (
                  <ActionForm
                    title="Mark as read"
                    path={`/notifications/${n.id}/read`}
                    omitBody
                  />
                ) : (
                  <span className="muted">Read</span>
                )}
              </article>
            ))}
          </div>
        )}
        <div className="pager">
          <Button
            variant="secondary"
            disabled={!page}
            onClick={() => setPage(page - 1)}
          >
            Previous
          </Button>
          <span>Page {page + 1}</span>
          <Button
            variant="secondary"
            disabled={list.length < 20}
            onClick={() => setPage(page + 1)}
          >
            Next
          </Button>
        </div>
      </Card>
    </>
  );
}
