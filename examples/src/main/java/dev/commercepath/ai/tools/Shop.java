package dev.commercepath.ai.tools;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The shop's own services, in memory: the catalogue, stock, carts and orders. Prices and stock come only from here,
 * never from the model. Every method is synchronized, which is enough for an example.
 */
public final class Shop {

    // region records
    public record Product(String sku, String name, String category, long priceRupees) {
    }

    public record ProductMatch(String sku, String name, long priceRupees, List<String> sizesInStock) {
    }

    public record CartLine(String sku, String name, String size, int quantity, long priceRupees, long lineRupees) {
    }

    public record Cart(List<CartLine> lines, long totalRupees) {

        /** The text a customer approves. It is built by the shop from the cart, never by the model. */
        public String describe() {
            if (lines.isEmpty()) {
                return "The cart is empty";
            }
            StringBuilder text = new StringBuilder();
            for (CartLine line : lines) {
                text.append(line.quantity()).append(" x ").append(line.name()).append(", UK ").append(line.size())
                        .append(", ").append(rupees(line.lineRupees())).append(". ");
            }
            return text.append("Total ").append(rupees(totalRupees)).toString();
        }
    }

    public record Order(String id, String customerId, List<CartLine> lines, long totalRupees) {
    }
    // endregion records

    private static final int MAX_QUANTITY = 5;

    private final Map<String, Product> products = new LinkedHashMap<>();
    private final Map<String, Map<String, Integer>> stock = new HashMap<>();       // sku -> size -> pairs
    private final Map<String, List<CartLine>> carts = new HashMap<>();             // customer -> lines
    private final List<Order> orders = new ArrayList<>();

    public static Shop withSampleCatalogue() {
        Shop shop = new Shop();
        shop.add(new Product("TR-2", "Trail Runner 2", "running shoes trail", 3_499), Map.of("8", 3, "9", 2, "10", 0));
        shop.add(new Product("RG-5", "Road Glide 5", "running shoes road", 4_299), Map.of("8", 5, "9", 1));
        shop.add(new Product("CW-1", "City Walker", "walking shoes", 2_199), Map.of("9", 4));
        shop.add(new Product("KS-3", "Kids Sprint 3", "kids running shoes", 1_499), Map.of("3", 6));
        return shop;
    }

    synchronized void add(Product product, Map<String, Integer> pairsBySize) {
        products.put(product.sku(), product);
        stock.put(product.sku(), new HashMap<>(pairsBySize));
    }

    public synchronized List<ProductMatch> search(String query, Long maxPriceRupees, String size) {
        List<String> words = Arrays.asList(query.toLowerCase(Locale.ROOT).split("\\s+"));
        List<ProductMatch> matches = new ArrayList<>();
        for (Product p : products.values()) {
            String text = (p.name() + " " + p.category()).toLowerCase(Locale.ROOT);
            List<String> sizes = stock.get(p.sku()).entrySet().stream()
                    .filter(e -> e.getValue() > 0).map(Map.Entry::getKey).sorted().toList();
            if (words.stream().allMatch(text::contains)
                    && (maxPriceRupees == null || p.priceRupees() <= maxPriceRupees)
                    && (size == null || sizes.contains(size))) {
                matches.add(new ProductMatch(p.sku(), p.name(), p.priceRupees(), sizes));
            }
        }
        return matches;
    }

    public synchronized int stock(String sku, String size) {
        return stock.getOrDefault(product(sku).sku(), Map.of()).getOrDefault(size, 0);
    }

    // region cart
    public synchronized Cart addToCart(String customerId, String sku, String size, int quantity) {
        Product product = product(sku);
        if (quantity < 1 || quantity > MAX_QUANTITY) {
            throw new ShopException("You can order 1 to " + MAX_QUANTITY + " pairs at a time");
        }
        List<CartLine> lines = carts.computeIfAbsent(customerId, c -> new ArrayList<>());
        int inCart = lines.stream().filter(l -> l.sku().equals(sku) && l.size().equals(size))
                .mapToInt(CartLine::quantity).sum();
        if (stock(sku, size) < inCart + quantity) {
            throw new ShopException("Only " + stock(sku, size) + " pairs of " + product.name() + " in UK " + size
                    + " are in stock");
        }
        lines.add(new CartLine(sku, product.name(), size, quantity, product.priceRupees(),
                product.priceRupees() * quantity));
        return cart(customerId);
    }

    /** The cart at today's prices: a price change after a line was added shows up here. */
    public synchronized Cart cart(String customerId) {
        List<CartLine> lines = carts.getOrDefault(customerId, List.of()).stream()
                .map(l -> {
                    long price = products.get(l.sku()).priceRupees();
                    return new CartLine(l.sku(), l.name(), l.size(), l.quantity(), price, price * l.quantity());
                })
                .toList();
        return new Cart(lines, lines.stream().mapToLong(CartLine::lineRupees).sum());
    }
    // endregion cart

    // region place-order
    /** Places the order only if the total is still the one the customer approved. */
    public synchronized Order placeOrder(String customerId, long approvedTotalRupees) {
        Cart cart = cart(customerId);
        if (cart.lines().isEmpty()) {
            throw new ShopException("The cart is empty");
        }
        if (cart.totalRupees() != approvedTotalRupees) {
            throw new ShopException("The total changed from " + rupees(approvedTotalRupees) + " to "
                    + rupees(cart.totalRupees()) + " after the customer approved it. Nothing was ordered");
        }
        for (CartLine line : cart.lines()) {
            if (stock(line.sku(), line.size()) < line.quantity()) {
                throw new ShopException(line.name() + " in UK " + line.size() + " sold out. Nothing was ordered");
            }
        }
        cart.lines().forEach(l -> stock.get(l.sku()).merge(l.size(), -l.quantity(), Integer::sum));
        carts.remove(customerId);
        Order order = new Order("O-" + (1001 + orders.size()), customerId, cart.lines(), cart.totalRupees());
        orders.add(order);
        return order;
    }
    // endregion place-order

    public synchronized void changePrice(String sku, long priceRupees) {
        Product p = product(sku);
        products.put(sku, new Product(sku, p.name(), p.category(), priceRupees));
    }

    public synchronized List<Order> orders() {
        return List.copyOf(orders);
    }

    private Product product(String sku) {
        Product product = products.get(sku);
        if (product == null) {
            throw new ShopException("No product has the code " + sku);
        }
        return product;
    }

    public static String rupees(long amount) {
        return "₹" + String.format(Locale.ROOT, "%,d", amount);
    }
}
