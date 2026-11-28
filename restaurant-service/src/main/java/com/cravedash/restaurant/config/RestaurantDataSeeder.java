package com.cravedash.restaurant.config;

import com.cravedash.restaurant.entity.MenuItem;
import com.cravedash.restaurant.entity.Restaurant;
import com.cravedash.restaurant.repository.RestaurantRepository;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.math.BigDecimal;

@Configuration
public class RestaurantDataSeeder {

    @Bean
    CommandLineRunner seedRestaurants(RestaurantRepository restaurantRepository) {
        return args -> {
            if (restaurantRepository.count() > 0) {
                return;
            }

            Restaurant spiceRoute = createRestaurant(
                    "Spice Route Kitchen", "Indian", "Authentic North Indian curries, biryanis, and tandoor specials.",
                    "42 MG Road, Indiranagar", "Bengaluru", "+91-80-41122334", "owner1", 4.7, 25);
            spiceRoute.addMenuItem(createItem("Paneer Tikka Masala", "Char-grilled cottage cheese in spiced tomato gravy",
                    "Main Course", new BigDecimal("320.00"), 40, true, 18));
            spiceRoute.addMenuItem(createItem("Hyderabadi Dum Biryani", "Slow-cooked aromatic basmati rice with saffron",
                    "Biryani", new BigDecimal("380.00"), 35, false, 20));
            spiceRoute.addMenuItem(createItem("Garlic Butter Naan", "Clay-oven leavened flatbread brushed with garlic butter",
                    "Breads", new BigDecimal("85.00"), 100, true, 8));
            spiceRoute.addMenuItem(createItem("Mango Lassi", "Chilled Alphonso mango yogurt smoothie",
                    "Beverages", new BigDecimal("140.00"), 50, true, 5));

            Restaurant bellaNapoli = createRestaurant(
                    "Bella Napoli Pizzeria", "Italian", "Wood-fired sourdough Neapolitan pizzas and handmade pastas.",
                    "18 Linking Road, Bandra West", "Mumbai", "+91-22-26401122", "owner1", 4.6, 30);
            bellaNapoli.addMenuItem(createItem("Margherita Classica", "San Marzano tomatoes, fior di latte, fresh basil",
                    "Pizza", new BigDecimal("450.00"), 30, true, 15));
            bellaNapoli.addMenuItem(createItem("Truffle Mushroom Risotto", "Arborio rice with wild mushrooms and truffle oil",
                    "Pasta & Risotto", new BigDecimal("520.00"), 20, true, 22));
            bellaNapoli.addMenuItem(createItem("Tiramisu", "Espresso-soaked savoiardi layered with mascarpone cream",
                    "Desserts", new BigDecimal("260.00"), 25, true, 5));

            Restaurant tokyoUmami = createRestaurant(
                    "Tokyo Umami Bowl", "Japanese", "Ramen broths, sushi rolls, and crispy katsu rice bowls.",
                    "105 Cyber Hub, DLF Phase 2", "Gurugram", "+91-124-4009988", "owner1", 4.8, 28);
            tokyoUmami.addMenuItem(createItem("Spicy Miso Ramen", "Rich fermented miso broth, noodles, corn, nori",
                    "Ramen", new BigDecimal("490.00"), 25, true, 16));
            tokyoUmami.addMenuItem(createItem("Avocado Cucumber Maki", "8-piece sushi roll with seasoned rice and wasabi",
                    "Sushi", new BigDecimal("340.00"), 30, true, 12));

            restaurantRepository.save(spiceRoute);
            restaurantRepository.save(bellaNapoli);
            restaurantRepository.save(tokyoUmami);
        };
    }

    private Restaurant createRestaurant(String name, String cuisine, String description, String address,
                                        String city, String phone, String owner, double rating, int eta) {
        Restaurant r = new Restaurant();
        r.setName(name);
        r.setCuisineType(cuisine);
        r.setDescription(description);
        r.setAddress(address);
        r.setCity(city);
        r.setPhone(phone);
        r.setOwnerUsername(owner);
        r.setRating(rating);
        r.setDeliveryTimeMinutes(eta);
        r.setOpen(true);
        return r;
    }

    private MenuItem createItem(String name, String desc, String category, BigDecimal price,
                                int stock, boolean veg, int prepTime) {
        MenuItem item = new MenuItem();
        item.setName(name);
        item.setDescription(desc);
        item.setCategory(category);
        item.setPrice(price);
        item.setStockQuantity(stock);
        item.setAvailable(stock > 0);
        item.setVegetarian(veg);
        item.setPreparationTimeMinutes(prepTime);
        return item;
    }
}
