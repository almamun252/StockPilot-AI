import { useState } from "react";
import { Fields, payload, type Field } from "./forms";
import { useApi } from "@/hooks/data";
import { Card, Details, ErrorPanel, Loading, DataTable } from "./common";
import { Button } from "./ui/button";
import type { Entity } from "@/types/api";
export function ReadReport({
  title,
  fields,
  path,
}: {
  title: string;
  fields: Field[];
  path: (body: Record<string, unknown>) => string;
}) {
  const [value, setValue] = useState<Record<string, unknown>>({});
  const [query, setQuery] = useState("");
  const [error, setError] = useState<unknown>();
  const q = useApi<Entity | Entity[]>(query, !!query);
  return (
    <Card title={title}>
      <form
        onSubmit={(e) => {
          e.preventDefault();
          try {
            setError(undefined);
            setQuery(path(payload(fields, value)));
          } catch (e) {
            setError(e);
          }
        }}
      >
        <Fields fields={fields} value={value} setValue={setValue} />
        <Button type="submit" variant="secondary">
          View report
        </Button>
      </form>
      <ErrorPanel error={error || q.error} />
      {q.isLoading && query ? (
        <Loading />
      ) : (
        q.data && (
          <div className="report-result">
            {Array.isArray(q.data) ? (
              <DataTable
                data={q.data}
                columns={
                  q.data.length
                    ? Object.keys(q.data[0])
                        .slice(0, 7)
                        .map((key) => ({ key }))
                    : []
                }
              />
            ) : (
              <Details data={q.data} />
            )}
          </div>
        )
      )}
    </Card>
  );
}
