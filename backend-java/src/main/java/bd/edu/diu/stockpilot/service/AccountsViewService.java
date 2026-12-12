package bd.edu.diu.stockpilot.service;

import java.math.*;
import java.time.*;
import java.util.*;

/** Builds a read-only owner ledger. Invoice payments are receipts, never a second expense. */
public final class AccountsViewService {
  private BigDecimal value(Map<String, Object> row, String key, String paisa) {
    Object value = row.get(key);
    if (value != null) return new BigDecimal(value.toString());
    value = row.get(paisa);
    return value == null ? null : new BigDecimal(value.toString()).movePointLeft(2);
  }

  private String date(Map<String, Object> row, String... keys) {
    for (String key : keys) if (row.get(key) != null) return row.get(key).toString();
    return "";
  }

  private boolean includes(String date, String from, String to) {
    String day = date.length() >= 10 ? date.substring(0, 10) : date;
    return (from == null || from.isBlank() || day.compareTo(from) >= 0)
        && (to == null || to.isBlank() || day.compareTo(to) <= 0);
  }

  public Map<String, Object> summarize(
      List<Map<String, Object>> owned,
      List<Map<String, Object>> sales,
      List<Map<String, Object>> invoices,
      String from,
      String to) {
    if (from != null && !from.isBlank()) LocalDate.parse(from);
    if (to != null && !to.isBlank()) LocalDate.parse(to);
    if (from != null && to != null && !from.isBlank() && !to.isBlank() && from.compareTo(to) > 0)
      throw new IllegalArgumentException("Start date follows end date");
    List<Map<String, Object>> events = new ArrayList<>(), allSales = new ArrayList<>();
    for (var stock : owned) {
      String product = Objects.toString(stock.get("product_id"), "");
      Object history = stock.get("sales");
      if (history instanceof List<?> list)
        for (Object item : list) {
          @SuppressWarnings("unchecked")
          var sale = new LinkedHashMap<>((Map<String, Object>) item);
          sale.put("productId", product);
          sale.put("stockId", stock.get("id"));
          allSales.add(sale);
        }
      BigDecimal acquired = value(stock, "acquisitionBdt", "acquisition_paisa");
      if (acquired != null)
        events.add(
            event(
                "ACQUISITION",
                stock.get("id"),
                product,
                acquired,
                date(stock, "origin_on", "stored_on"),
                null));
      Object costs = stock.get("expenses");
      if (costs instanceof List<?> list)
        for (Object item : list) {
          @SuppressWarnings("unchecked")
          var expense = (Map<String, Object>) item;
          events.add(
              event(
                  Objects.toString(expense.get("category"), "EXPENSE"),
                  expense.get("id"),
                  product,
                  value(expense, "amountBdt", "amount_paisa"),
                  date(expense, "spent_on", "spentOn"),
                  null));
        }
    }
    allSales.addAll(sales);
    BigDecimal revenue = BigDecimal.ZERO, profit = BigDecimal.ZERO, allocated = BigDecimal.ZERO;
    boolean complete = true;
    Map<String, Map<String, Object>> products = new LinkedHashMap<>();
    for (var sale : allSales) {
      String when = date(sale, "sold_on", "sold_at", "soldAt"),
          product = Objects.toString(sale.getOrDefault("productId", sale.get("product_id")), "");
      if (!includes(when, from, to)) continue;
      BigDecimal income = value(sale, "revenueBdt", "revenue_paisa"),
          result =
              value(
                  sale,
                  sale.containsKey("realizedProfitBdt") ? "realizedProfitBdt" : "profitBdt",
                  "profit_paisa");
      if (income == null) continue;
      revenue = revenue.add(income);
      if (result == null) complete = false;
      else {
        profit = profit.add(result);
        allocated = allocated.add(income.subtract(result));
      }
      var event =
          event(
              "SALE",
              sale.get("id"),
              product,
              income,
              when,
              sale.get("quantityKg") != null
                  ? sale.get("quantityKg")
                  : sale.get("quantity_grams") == null
                      ? null
                      : new BigDecimal(sale.get("quantity_grams").toString())
                          .movePointLeft(3)
                          .toPlainString());
      event.put("profitBdt", result == null ? null : result.toPlainString());
      event.put("stockId", sale.get("stockId"));
      events.add(event);
      var summary =
          products.computeIfAbsent(
              product,
              key -> {
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("productId", key);
                row.put("revenueBdt", "0.00");
                row.put("profitBdt", "0.00");
                return row;
              });
      summary.put(
          "revenueBdt",
          new BigDecimal(summary.get("revenueBdt").toString()).add(income).toPlainString());
      summary.put(
          "profitBdt",
          summary.get("profitBdt") == null || result == null
              ? null
              : new BigDecimal(summary.get("profitBdt").toString()).add(result).toPlainString());
    }
    events.removeIf(row -> !includes(row.get("date").toString(), from, to));
    events.sort(
        Comparator.comparing((Map<String, Object> row) -> row.get("date").toString()).reversed());
    BigDecimal paid = BigDecimal.ZERO, outstanding = BigDecimal.ZERO;
    for (var invoice : invoices)
      if ("ISSUED".equals(invoice.get("status"))) {
        BigDecimal payment = value(invoice, "paidBdt", "paid_paisa"),
            due = value(invoice, "outstandingBdt", "outstanding_paisa");
        if (payment != null) paid = paid.add(payment);
        if (due != null) outstanding = outstanding.add(due);
      }
    Map<String, Object> view = new LinkedHashMap<>();
    view.put("revenueBdt", revenue.toPlainString());
    view.put("profitBdt", complete ? profit.toPlainString() : null);
    view.put("allocatedCostsBdt", complete ? allocated.toPlainString() : null);
    view.put("outstandingBdt", outstanding.toPlainString());
    view.put("paidBillsBdt", paid.toPlainString());
    view.put("transactions", events);
    view.put("products", new ArrayList<>(products.values()));
    view.put("bills", invoices);
    view.put("costsComplete", complete);
    view.put("billScope", "ALL_TIME");
    return view;
  }

  private Map<String, Object> event(
      String type, Object id, String product, BigDecimal amount, String date, Object quantity) {
    Map<String, Object> row = new LinkedHashMap<>();
    row.put("type", type);
    row.put("id", id);
    row.put("productId", product);
    row.put("amountBdt", amount == null ? null : amount.toPlainString());
    row.put("date", date);
    row.put("quantityKg", quantity);
    return row;
  }
}
