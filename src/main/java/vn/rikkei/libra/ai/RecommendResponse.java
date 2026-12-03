package vn.rikkei.libra.ai;

import java.util.List;

public record RecommendResponse(String query, List<RecommendationItem> items, String model) {
}
