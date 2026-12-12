import {useLocale} from "@/i18n/provider";
import {
  ResponsiveContainer,
  LineChart,
  Line,
  AreaChart,
  Area,
  BarChart,
  Bar,
  PieChart,
  Pie,
  Cell,
  XAxis,
  YAxis,
  CartesianGrid,
  Tooltip,
  Legend,
} from "recharts";
import { Card, Empty } from "./common";
import type { Entity } from "@/types/api";
import { plot, label } from "@/utils/format";
const colors = ["#178365", "#82b7a4", "#dda759", "#6986a5", "#a594c4"];
export function Chart({
  title,
  data,
  x,
  series,
  kind = "line",
  note,
}: {
  title: string;
  data: Entity[];
  x: string;
  series: string[];
  kind?: "line" | "area" | "bar" | "donut";
  note?: string;
}) {
  const {t}=useLocale();
  const real = data.filter((r) => series.some((k) => plot(r[k]) !== null));
  const points = real.map((r) => ({
    ...r,
    ...Object.fromEntries(series.map((k) => [k, plot(r[k])])),
  }));
  return (
    <Card title={title} aside={<span className="chart-key">{t("Recorded data")}</span>}>
      {!real.length ? (
        <Empty
          text="No data available"
          description="No recorded values are available for this chart."
        />
      ) : (
        <div className="chart" role="img" aria-label={title}>
          <ResponsiveContainer width="100%" height="100%">
            {kind === "donut" ? (
              <PieChart>
                <Pie
                  data={points}
                  dataKey={series[0]}
                  nameKey={x}
                  innerRadius={63}
                  outerRadius={95}
                  paddingAngle={3}
                >
                  {points.map((_, i) => (
                    <Cell key={i} fill={colors[i % colors.length]} />
                  ))}
                </Pie>
                <Tooltip />
                <Legend />
              </PieChart>
            ) : kind === "bar" ? (
              <BarChart data={points}>
                <CartesianGrid vertical={false} stroke="var(--border)" />
                <XAxis dataKey={x} tick={{ fontSize: 11 }} />
                <YAxis tick={{ fontSize: 11 }} />
                <Tooltip
                  contentStyle={{
                    background: "var(--surface)",
                    border: "1px solid var(--border)",
                    borderRadius: 10,
                  }}
                />
                <Legend />
                {series.map((s, i) => (
                  <Bar
                    key={s}
                    dataKey={s}
                    name={label(s)}
                    fill={colors[i]}
                    radius={[4, 4, 0, 0]}
                  />
                ))}
              </BarChart>
            ) : kind === "area" ? (
              <AreaChart data={points}>
                <CartesianGrid vertical={false} stroke="var(--border)" />
                <XAxis dataKey={x} tick={{ fontSize: 11 }} />
                <YAxis tick={{ fontSize: 11 }} />
                <Tooltip />
                <Legend />
                {series.map((s, i) => (
                  <Area
                    key={s}
                    dataKey={s}
                    name={label(s)}
                    stroke={colors[i]}
                    fill={colors[i]}
                    fillOpacity={0.12}
                    connectNulls={false}
                  />
                ))}
              </AreaChart>
            ) : (
              <LineChart data={points}>
                <CartesianGrid vertical={false} stroke="var(--border)" />
                <XAxis dataKey={x} tick={{ fontSize: 11 }} />
                <YAxis tick={{ fontSize: 11 }} />
                <Tooltip
                  contentStyle={{
                    background: "var(--surface)",
                    border: "1px solid var(--border)",
                    borderRadius: 10,
                  }}
                />
                <Legend />
                {series.map((s, i) => (
                  <Line
                    key={s}
                    dataKey={s}
                    name={label(s)}
                    stroke={colors[i]}
                    strokeWidth={2}
                    strokeDasharray={
                      s.toLowerCase().includes("forecast") ? "6 4" : undefined
                    }
                    dot={{ r: 3 }}
                    connectNulls={false}
                  />
                ))}
              </LineChart>
            )}
          </ResponsiveContainer>
        </div>
      )}
      {note && <p className="chart-note">{note}</p>}
    </Card>
  );
}
