package bd.edu.diu.stockpilot.service.demo;

import java.util.*;
import java.util.regex.*;

/**
 * Conservative dependency planning: a user reference preserves the entire related seed component.
 */
public final class SeedCleanupPlanner {
  public static final class Record {
    private final String id, kind;
    private final boolean knownSeed, unchanged;
    private final Set<String> references;

    public Record(
        String id, String kind, boolean knownSeed, boolean unchanged, Set<String> references) {
      this.id = id;
      this.kind = kind;
      this.knownSeed = knownSeed;
      this.unchanged = unchanged;
      this.references = references;
    }

    public String getId() {
      return id;
    }

    public String getKind() {
      return kind;
    }

    public boolean isKnownSeed() {
      return knownSeed;
    }

    public boolean isUnchanged() {
      return unchanged;
    }

    public Set<String> getReferences() {
      return references;
    }
  }

  public static final class Plan {
    private final Map<String, List<String>> removable;
    private final Map<String, Integer> retained;

    Plan(Map<String, List<String>> removable, Map<String, Integer> retained) {
      this.removable = removable;
      this.retained = retained;
    }

    public Map<String, List<String>> getRemovable() {
      return removable;
    }

    public Map<String, Integer> getRetained() {
      return retained;
    }
  }

  public Plan plan(List<Record> records, Set<String> externallyReferenced) {
    Set<String> candidates = new LinkedHashSet<>(), known = new LinkedHashSet<>();
    for (var row : records)
      if (row.knownSeed) {
        known.add(row.id);
        if (row.unchanged) candidates.add(row.id);
      }
    Map<String, Set<String>> graph = new HashMap<>();
    for (String id : known) graph.put(id, new HashSet<>());
    Set<String> protectedIds = new HashSet<>(externallyReferenced);
    for (String id : known) if (!candidates.contains(id)) protectedIds.add(id);
    for (var row : records)
      for (String reference : row.references)
        if (known.contains(reference)) {
          if (known.contains(row.id)) {
            graph.get(row.id).add(reference);
            graph.get(reference).add(row.id);
          } else protectedIds.add(reference);
        }
    Deque<String> queue = new ArrayDeque<>();
    for (String id : protectedIds) if (known.contains(id)) queue.add(id);
    Set<String> visited = new HashSet<>();
    while (!queue.isEmpty()) {
      String id = queue.removeFirst();
      if (!visited.add(id)) continue;
      queue.addAll(graph.get(id));
    }
    Map<String, List<String>> removable = new LinkedHashMap<>();
    Map<String, Integer> retained = new LinkedHashMap<>();
    for (var row : records) {
      if (candidates.contains(row.id) && !visited.contains(row.id))
        removable.computeIfAbsent(row.kind, key -> new ArrayList<>()).add(row.id);
      else if (row.knownSeed) retained.merge(row.kind, 1, Integer::sum);
    }
    return new Plan(removable, retained);
  }

  private static final Pattern ID =
      Pattern.compile(
          "[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}");

  public static Set<String> references(Object value) {
    Set<String> result = new HashSet<>();
    collect(value, result);
    return result;
  }

  private static void collect(Object value, Set<String> result) {
    if (value instanceof Map<?, ?> map) {
      for (Object item : map.values()) collect(item, result);
    } else if (value instanceof Iterable<?> list) {
      for (Object item : list) collect(item, result);
    } else if (value instanceof String text) {
      Matcher matcher = ID.matcher(text);
      while (matcher.find()) result.add(matcher.group().toLowerCase(Locale.ROOT));
    }
  }

  public static boolean same(Object first, Object second) {
    if (first instanceof Number a && second instanceof Number b)
      return new java.math.BigDecimal(a.toString())
              .compareTo(new java.math.BigDecimal(b.toString()))
          == 0;
    if (first instanceof Map<?, ?> a && second instanceof Map<?, ?> b) {
      if (!a.keySet().equals(b.keySet())) return false;
      for (Object key : a.keySet()) if (!same(a.get(key), b.get(key))) return false;
      return true;
    }
    if (first instanceof List<?> a && second instanceof List<?> b) {
      if (a.size() != b.size()) return false;
      for (int i = 0; i < a.size(); i++) if (!same(a.get(i), b.get(i))) return false;
      return true;
    }
    return Objects.equals(first, second);
  }
}
