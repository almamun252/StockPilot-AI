import { useLocation } from "react-router-dom";
import { Reference } from "./forms";
import { kindFor } from "./lookup";
import { useEffect, useState, type ReactNode } from "react";
import { useApi } from "@/hooks/data";
import { params, rows } from "@/api/client";
import type { Entity, Page } from "@/types/api";
import {
  Card,
  PageHeading,
  DataTable,
  Pager,
  Details,
  Loading,
  ErrorPanel,
  type Column,
} from "./common";
import { Modal } from "./ui/dialog";
import { Button } from "./ui/button";
import { ActionForm, type Field } from "./forms";
import { useLocale } from "@/i18n/provider";
export function QueryCard({
  title,
  path,
  table = false,
}: {
  title: string;
  path: string;
  table?: boolean;
}) {
  const q = useApi<Entity | Entity[]>(path);
  return (
    <Card title={title}>
      {q.isLoading ? (
        <Loading />
      ) : q.error ? (
        <ErrorPanel error={q.error} retry={() => void q.refetch()} />
      ) : Array.isArray(q.data) ? (
        table ? (
          <DataTable
            data={q.data}
            columns={
              q.data.length
                ? Object.keys(q.data[0])
                    .slice(0, 6)
                    .map((key) => ({ key }))
                : []
            }
          />
        ) : (
          q.data.map((v, i) => <Details key={i} data={v} />)
        )
      ) : (
        q.data && <Details data={q.data} />
      )}
    </Card>
  );
}
export function ResourcePage({
  title,
  description,
  path,
  columns,
  fields,
  canCreate = false,
  canEdit = false,
  filters = [],
  detail,
  createFixed = {},
  array = false,
}: {
  title: string;
  description: string;
  path: string;
  columns: Column[];
  fields?: Field[];
  canCreate?: boolean;
  canEdit?: boolean;
  filters?: { name: string; options?: string[]; label?: string }[];
  detail?: (r: Entity) => ReactNode;
  createFixed?: Entity;
  array?: boolean;
}) {
  const { t } = useLocale();
  const route = useLocation();
  const [page, setPage] = useState(0);
  const [filter, setFilter] = useState<Record<string, string>>(() =>
    Object.fromEntries(
      filters.map((f) => [
        f.name,
        new URLSearchParams(location.search).get(f.name) || "",
      ]),
    ),
  );
  const [selected, setSelected] = useState<Entity | null>(() => {
    const id = new URLSearchParams(location.search).get("record");
    return id ? { id } : null;
  });
  useEffect(() => {
    const query = new URLSearchParams(route.search);
    setFilter(
      Object.fromEntries(filters.map((f) => [f.name, query.get(f.name) || ""])),
    );
    const id = query.get("record");
    setSelected(id ? { id } : null);
    setPage(0);
  }, [route.pathname, route.search]);
  const [term, setTerm] = useState("");
  const [search, setSearch] = useState("");
  const query = useApi<Page<Entity> | Entity[]>(
    path +
      params({ ...filter, ...(!array ? { q: search } : {}), page, size: 20 }),
  );
  const record = useApi<Entity>(
    selected?.id ? `${path}/${selected.id}` : "",
    !!selected?.id,
  );
  return (
    <>
      <PageHeading
        title={title}
        description={description}
        action={
          canCreate &&
          fields && (
            <ActionForm
              title={`Create ${title.toLowerCase()}`}
              path={path}
              fields={fields}
              fixed={createFixed}
            />
          )
        }
      />
      <Card>
        <form
          className="filters"
          onSubmit={(e) => {
            e.preventDefault();
            setSearch(term);
            setPage(0);
          }}
        >
          {!array && (
            <>
              <input
                aria-label={t("Search")}
                placeholder={`Search ${title.toLowerCase()}…`}
                value={term}
                onChange={(e) => setTerm(e.target.value)}
              />
              <Button type="submit" variant="secondary">
                {t("Search")}
              </Button>
            </>
          )}
          {filters.map((f) => (
            <label key={f.name}>
              <span>{f.label || f.name}</span>
              {f.options ? (
                <select
                  value={filter[f.name] || ""}
                  onChange={(e) => {
                    setFilter({ ...filter, [f.name]: e.target.value });
                    setPage(0);
                  }}
                >
                  <option value="">All</option>
                  {f.options.map((o) => (
                    <option key={o} value={o}>
                      {t(o)}
                    </option>
                  ))}
                </select>
              ) : (
                <Reference
                  path={
                    (
                      {
                        warehouse: "/warehouses",
                        batch: "/batches",
                        person: "/users",
                        category: "/product-categories",
                        product: "/products",
                        unit: "/storage-units",
                        market: "/markets",
                      } as Record<string, string>
                    )[kindFor(f.name) || "product"]
                  }
                  value={filter[f.name] || ""}
                  onChange={(value) => {
                    setFilter({ ...filter, [f.name]: value });
                    setPage(0);
                  }}
                />
              )}
            </label>
          ))}
          <Button
            variant="ghost"
            type="button"
            onClick={() => void query.refetch()}
          >
            Refresh
          </Button>
        </form>
        {query.isLoading ? (
          <Loading />
        ) : (
          <>
            <ErrorPanel
              error={query.error}
              retry={() => void query.refetch()}
            />
            {!query.error && (
              <DataTable
                data={rows(query.data)}
                columns={columns}
                onSelect={setSelected}
              />
            )}
            <Pager data={query.data} page={page} onPage={setPage} />
          </>
        )}
      </Card>
      <Modal
        open={!!selected}
        onOpenChange={(open) => {
          if (!open) setSelected(null);
        }}
        title={`${title} details`}
        description="Authoritative record details and available actions."
      >
        {record.isLoading ? (
          <Loading />
        ) : record.error ? (
          <ErrorPanel error={record.error} />
        ) : (
          record.data && (
            <>
              <Details data={record.data} />
              <div className="actions">
                {canEdit && fields && (
                  <ActionForm
                    title="Edit record"
                    method="PUT"
                    path={`${path}/${record.data.id}`}
                    fields={fields}
                    initial={record.data}
                  />
                )}
              </div>
              {detail?.(record.data)}
            </>
          )
        )}
      </Modal>
    </>
  );
}
