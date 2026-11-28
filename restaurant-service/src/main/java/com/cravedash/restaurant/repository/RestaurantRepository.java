package com.cravedash.restaurant.repository;

import com.cravedash.restaurant.entity.Restaurant;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface RestaurantRepository extends JpaRepository<Restaurant, Long> {

    List<Restaurant> findByOpenTrue();

    List<Restaurant> findByCityIgnoreCase(String city);

    List<Restaurant> findByCuisineTypeIgnoreCase(String cuisineType);

    @Query("""
            SELECT r FROM Restaurant r
            WHERE (:city IS NULL OR LOWER(r.city) = LOWER(:city))
              AND (:cuisine IS NULL OR LOWER(r.cuisineType) = LOWER(:cuisine))
              AND (:openOnly IS NULL OR :openOnly = FALSE OR r.open = TRUE)
              AND (:query IS NULL OR LOWER(r.name) LIKE LOWER(CONCAT('%', :query, '%'))
                   OR LOWER(r.cuisineType) LIKE LOWER(CONCAT('%', :query, '%')))
            ORDER BY r.rating DESC, r.id ASC
            """)
    List<Restaurant> searchRestaurants(
            @Param("city") String city,
            @Param("cuisine") String cuisine,
            @Param("openOnly") Boolean openOnly,
            @Param("query") String query
    );
}
