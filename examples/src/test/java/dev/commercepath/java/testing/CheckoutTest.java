package dev.commercepath.java.testing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import dev.commercepath.java.testing.Checkout.Line;
import dev.commercepath.java.testing.Checkout.Order;
import dev.commercepath.java.testing.Checkout.OutOfStock;
import dev.commercepath.java.testing.Checkout.Placed;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)   // creates the @Mock fields, and uses strict stubs by default
class CheckoutTest {

    @Mock
    private Checkout.Prices prices;

    @Mock
    private Checkout.Stock stock;

    @Mock
    private Checkout.Orders orders;

    @Captor
    private ArgumentCaptor<Order> saved;

    private static final List<Line> CART = List.of(new Line("RUN-9", 1), new Line("SOX-1", 3));

    // region placed
    @Test
    void pricesComeFromThePriceServiceAndTheOrderIsSaved() {
        when(stock.reserve("RUN-9", 1)).thenReturn(true);
        when(stock.reserve("SOX-1", 3)).thenReturn(true);
        when(prices.pricePaise("RUN-9")).thenReturn(3_999_00L);
        when(prices.pricePaise("SOX-1")).thenReturn(199_00L);
        when(orders.save(any())).thenReturn("41");

        var result = new Checkout(prices, stock, orders).place("key-1", "c-7", CART);

        assertThat(result).isEqualTo(new Placed("41", 4_596_00L));
        verify(orders).save(saved.capture());
        assertThat(saved.getValue()).isEqualTo(new Order("key-1", "c-7", CART, 4_596_00L));
        verify(stock, never()).release(any(), anyInt());
    }
    // endregion placed

    // region out-of-stock
    @Test
    void outOfStockReleasesWhatWasReservedAndSavesNothing() {
        when(stock.reserve("RUN-9", 1)).thenReturn(true);
        when(stock.reserve("SOX-1", 3)).thenReturn(false);

        var result = new Checkout(prices, stock, orders).place("key-1", "c-7", CART);

        assertThat(result).isEqualTo(new OutOfStock("SOX-1"));
        verify(stock).release("RUN-9", 1);
        verifyNoInteractions(prices, orders);
    }
    // endregion out-of-stock

    // region failure
    @Test
    void aPriceServiceFailureReleasesTheStockThenRethrows() {
        when(stock.reserve("RUN-9", 1)).thenReturn(true);
        when(stock.reserve("SOX-1", 3)).thenReturn(true);
        when(prices.pricePaise("RUN-9")).thenThrow(new IllegalStateException("price service down"));

        assertThatThrownBy(() -> new Checkout(prices, stock, orders).place("key-1", "c-7", CART))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("price service down");

        InOrder order = inOrder(stock);
        order.verify(stock).release("RUN-9", 1);
        order.verify(stock).release("SOX-1", 3);
        verify(orders, never()).save(any());
    }
    // endregion failure

    // region fakes
    @Test
    void smallInterfacesNeedNoMockingLibrary() {
        Map<String, Long> priceList = Map.of("RUN-9", 3_999_00L, "SOX-1", 199_00L);
        Checkout.Prices fakePrices = priceList::get;
        List<Order> savedOrders = new ArrayList<>();
        Checkout.Orders fakeOrders = order -> {
            savedOrders.add(order);
            return String.valueOf(savedOrders.size());
        };
        Checkout.Stock plentyOfStock = new Checkout.Stock() {
            @Override
            public boolean reserve(String sku, int quantity) {
                return true;
            }

            @Override
            public void release(String sku, int quantity) {}
        };

        var result = new Checkout(fakePrices, plentyOfStock, fakeOrders).place("key-1", "c-7", CART);

        assertThat(result).isEqualTo(new Placed("1", 4_596_00L));
        assertThat(savedOrders).extracting(Order::totalPaise).containsExactly(4_596_00L);
    }
    // endregion fakes

    @Test
    void anEmptyCartIsSavedWithATotalOfZero() {
        when(orders.save(any())).thenReturn("42");

        var result = new Checkout(prices, stock, orders).place("key-2", "c-7", List.of());

        assertThat(result).isEqualTo(new Placed("42", 0));
        verifyNoInteractions(prices, stock);
    }

    @Test
    void aFailedReleaseIsNotRepeatedAndTheRestAreStillReleased() {
        when(stock.reserve("RUN-9", 1)).thenReturn(true);
        when(stock.reserve("SOX-1", 3)).thenReturn(true);
        when(stock.reserve("CAP-4", 1)).thenReturn(false);
        doThrow(new IllegalStateException("stock service down")).when(stock).release("RUN-9", 1);
        List<Line> cart = List.of(new Line("RUN-9", 1), new Line("SOX-1", 3), new Line("CAP-4", 1));

        assertThatThrownBy(() -> new Checkout(prices, stock, orders).place("k", "c-7", cart))
                .hasMessage("stock service down");
        verify(stock, times(1)).release("RUN-9", 1);
        verify(stock, times(1)).release("SOX-1", 3);
        verifyNoInteractions(prices, orders);
    }

    @Test
    void aSaveFailureAlsoReleasesTheStock() {
        when(stock.reserve("RUN-9", 1)).thenReturn(true);
        when(prices.pricePaise("RUN-9")).thenReturn(3_999_00L);
        when(orders.save(any())).thenThrow(new IllegalStateException("database down"));

        assertThatThrownBy(() -> new Checkout(prices, stock, orders).place("k", "c", List.of(new Line("RUN-9", 1))))
                .hasMessage("database down");
        verify(stock).release("RUN-9", 1);
    }
}
