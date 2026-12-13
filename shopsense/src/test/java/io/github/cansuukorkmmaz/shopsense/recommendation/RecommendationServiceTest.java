package io.github.cansuukorkmmaz.shopsense.recommendation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.github.cansuukorkmmaz.shopsense.catalog.CatalogDtos.ProductResponse;
import io.github.cansuukorkmmaz.shopsense.catalog.Product;
import io.github.cansuukorkmmaz.shopsense.catalog.ProductRepository;
import io.github.cansuukorkmmaz.shopsense.catalog.ProductService;
import io.github.cansuukorkmmaz.shopsense.recommendation.RecommendationDtos.RecommendationResponse;
import io.github.cansuukorkmmaz.shopsense.recommendation.RecommendationDtos.RecommendedProduct;
import io.github.cansuukorkmmaz.shopsense.recommendation.RecommendationDtos.Source;
import io.github.cansuukorkmmaz.shopsense.support.TestData;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import java.net.URI;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class RecommendationServiceTest {

    @Mock
    private RecommenderClient client;
    @Mock
    private RecommendationCache cache;
    @Mock
    private PopularProductService popularProducts;
    @Mock
    private ProductRepository productRepository;
    @Mock
    private ProductService productService;

    private RecommendationService service;

    private final Product p1 = TestData.product(1, "i00001", "10.00", 5);
    private final Product p2 = TestData.product(2, "i00002", "20.00", 5);
    private final Product soldOut = TestData.product(3, "i00003", "30.00", 0);
    private final Product p4 = TestData.product(4, "i00004", "40.00", 5);

    @BeforeEach
    void setUp() {
        var properties = new RecommenderProperties(URI.create("http://engine"), null, Duration.ofSeconds(1),
                Duration.ofSeconds(1), "shop-", 10);
        service = new RecommendationService(client, properties, cache, popularProducts, productRepository,
                productService);
        lenient().when(cache.get(any())).thenReturn(Optional.empty());
        lenient().when(popularProducts.popularProducts())
                .thenReturn(List.of(ProductResponse.from(p4), ProductResponse.from(p1)));
    }

    @Test
    void keepsEngineOrderAndDropsUnknownOrUnavailableProducts() {
        when(client.recommendForUser("shop-7", 60)).thenReturn(engineResponse("i00002", "i99999", "i00003", "i00001"));
        when(productRepository.findAllBySkuIn(any())).thenReturn(List.of(p1, p2, soldOut));

        RecommendationResponse response = service.forUser(7L, 2);

        assertThat(response.source()).isEqualTo(Source.RECOMMENDER);
        assertThat(response.strategy()).isEqualTo("personalized");
        assertThat(ids(response)).containsExactly(2L, 1L);
        assertThat(response.items().getFirst().reason()).isEqualTo("because of i00002");
        assertThat(response.items().getFirst().score()).isEqualTo(0.9);
        verify(cache).put(any(), any());
    }

    @Test
    void shortEngineListsAreToppedUpWithPopularProducts() {
        when(client.recommendForUser("shop-7", 60)).thenReturn(engineResponse("i00001"));
        when(productRepository.findAllBySkuIn(any())).thenReturn(List.of(p1));

        RecommendationResponse response = service.forUser(7L, 3);

        assertThat(response.source()).isEqualTo(Source.RECOMMENDER);
        assertThat(ids(response)).containsExactly(1L, 4L);
        assertThat(response.items().get(1).reason()).isEqualTo(RecommendationService.POPULAR_REASON);
    }

    @Test
    void fallsBackToPopularProductsWhenTheEngineFails() {
        when(client.recommendForUser(anyString(), anyInt()))
                .thenThrow(new RecommenderClientException.Unavailable("boom", null));

        RecommendationResponse response = service.forUser(7L, 5);

        assertThat(response.source()).isEqualTo(Source.FALLBACK);
        assertThat(response.strategy()).isNull();
        assertThat(ids(response)).containsExactly(4L, 1L);
        verify(cache, never()).put(any(), any());
    }

    @Test
    void fallsBackWhenTheCircuitIsOpen() {
        when(client.recommendForUser(anyString(), anyInt()))
                .thenThrow(CallNotPermittedException.createCallNotPermittedException(CircuitBreaker.ofDefaults("test")));

        assertThat(service.forUser(7L, 5).source()).isEqualTo(Source.FALLBACK);
    }

    @Test
    void servesCachedRankingWithoutCallingTheEngine() {
        var cached = new RecommendationResponse(Source.RECOMMENDER, "personalized", List.of(
                new RecommendedProduct(ProductResponse.from(p2), 0.8, "x"),
                new RecommendedProduct(ProductResponse.from(p1), 0.7, "y")));
        when(cache.get(7L)).thenReturn(Optional.of(cached));

        RecommendationResponse response = service.forUser(7L, 1);

        assertThat(ids(response)).containsExactly(2L);
        verify(client, never()).recommendForUser(anyString(), anyInt());
    }

    @Test
    void similarItemsExcludeTheProductItselfAndFallBackToItsCategory() {
        when(productService.findActive(1L)).thenReturn(p1);
        when(client.similarItems(anyString(), anyInt()))
                .thenThrow(new RecommenderClientException.Unavailable("down", null));
        when(productRepository.findPurchasableInCategory(any(), any(), any())).thenReturn(List.of(p2));

        RecommendationResponse response = service.similarTo(1L, 2);

        assertThat(response.source()).isEqualTo(Source.FALLBACK);
        assertThat(ids(response)).containsExactly(2L, 4L);
        assertThat(response.items().getFirst().reason()).isEqualTo(RecommendationService.SAME_CATEGORY_REASON);
    }

    private static List<Long> ids(RecommendationResponse response) {
        return response.items().stream().map(r -> r.product().id()).toList();
    }

    private static EngineDtos.RecommendationResponse engineResponse(String... itemIds) {
        List<EngineDtos.Item> items = new java.util.ArrayList<>();
        double score = 0.9;
        for (String id : itemIds) {
            items.add(new EngineDtos.Item(id, "title", score,
                    new EngineDtos.Explanation("collaborative", "because of " + id)));
            score -= 0.1;
        }
        return new EngineDtos.RecommendationResponse("shop-7", "personalized", 3, items);
    }
}
