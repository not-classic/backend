package com.notclassic.catalog;

import com.notclassic.support.AbstractDemoIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** API publique du catalogue telle que la boutique la consomme, sur les vraies données de démo. */
class DemoCatalogIT extends AbstractDemoIntegrationTest {

    @Autowired
    MockMvc mvc;

    @Test
    void listsActiveProductsOnlyNewestFirst() throws Exception {
        mvc.perform(get("/api/v1/catalog/products"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page.totalElements").value(15))
                .andExpect(jsonPath("$.content[0].slug").value("foulard-bogolan-ocre"))
                .andExpect(jsonPath("$.content[*].slug", not(hasItem("prototype-hoodie-rouge"))));
    }

    @Test
    void filtersByCategoryColorSizeCollectionTypeStockAndPrice() throws Exception {
        mvc.perform(get("/api/v1/catalog/products").param("category", "polos"))
                .andExpect(jsonPath("$.page.totalElements").value(3));
        mvc.perform(get("/api/v1/catalog/products").param("color", "OLIVE"))
                .andExpect(jsonPath("$.content[0].slug").value("street-polo-olive"))
                .andExpect(jsonPath("$.page.totalElements").value(1));
        mvc.perform(get("/api/v1/catalog/products").param("collectionType", "LIMITED_EDITION"))
                .andExpect(jsonPath("$.page.totalElements").value(2));
        // XXL : seul le t-shirt noir en a en stock (le polo blanc XXL est épuisé)
        mvc.perform(get("/api/v1/catalog/products").param("size", "XXL").param("inStock", "true"))
                .andExpect(jsonPath("$.page.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].slug").value("essential-tee-noir"));
        mvc.perform(get("/api/v1/catalog/products").param("maxPrice", "20000").param("sort", "price,asc"))
                .andExpect(jsonPath("$.page.totalElements").value(7))
                .andExpect(jsonPath("$.content[*].price.amount", everyItem(org.hamcrest.Matchers.lessThanOrEqualTo(20000))));
        mvc.perform(get("/api/v1/catalog/products").param("sort", "price,desc").param("pageSize", "1"))
                .andExpect(jsonPath("$.content[0].slug").value("coach-jacket-not-for-everyone"))
                .andExpect(jsonPath("$.page.totalPages").value(15));
        mvc.perform(get("/api/v1/catalog/products").param("q", "hoodie"))
                .andExpect(jsonPath("$.page.totalElements").value(3));
        mvc.perform(get("/api/v1/catalog/products").param("category", "casquettes").param("size", "UNIQUE"))
                .andExpect(jsonPath("$.page.totalElements").value(3));
    }

    @Test
    void productPageIsLocalizedWithStockLevelsAndSizeGuide() throws Exception {
        mvc.perform(get("/api/v1/catalog/products/camo-sleeve-polo").header(HttpHeaders.ACCEPT_LANGUAGE, "en-US,en;q=0.9"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Camo Sleeve Polo"))
                .andExpect(jsonPath("$.category.name").value("Polos"))
                .andExpect(jsonPath("$.exclusive").value(true))
                .andExpect(jsonPath("$.collections[0].type").value("LIMITED_EDITION"))
                .andExpect(jsonPath("$.sizes[*].label").value(org.hamcrest.Matchers.contains("M", "L", "XL")))
                .andExpect(jsonPath("$.variants[?(@.stockLevel == 'SOLD_OUT')].available").value(hasItem(false)))
                .andExpect(jsonPath("$.variants[?(@.stockLevel == 'LOW_STOCK')].remaining").value(hasItem(1)))
                .andExpect(jsonPath("$.sizeGuide.measurements.unit").value("cm"))
                .andExpect(jsonPath("$.sizeGuide.note").value("Straight fit, tailored at the shoulders."))
                .andExpect(jsonPath("$.composition").value("95% cotton, 5% elastane"))
                .andExpect(jsonPath("$.fabricDetails", containsString("260 gsm")));

        mvc.perform(get("/api/v1/catalog/products/mindset-polo-blanc"))
                .andExpect(jsonPath("$.name").value("Mindset Polo — Blanc"))
                .andExpect(jsonPath("$.media.length()").value(3));
    }

    @Test
    void draftAndUnknownProductsAreNotFound() throws Exception {
        mvc.perform(get("/api/v1/catalog/products/prototype-hoodie-rouge"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("catalog.product-not-found"));
        mvc.perform(get("/api/v1/catalog/collections/nope")).andExpect(status().isNotFound());
    }

    @Test
    void collectionsCategoriesAndFacets() throws Exception {
        mvc.perform(get("/api/v1/catalog/categories"))
                .andExpect(jsonPath("$.length()").value(6))
                .andExpect(jsonPath("$[0].slug").value("t-shirts"));
        mvc.perform(get("/api/v1/catalog/collections/mindset-drop-01").header(HttpHeaders.ACCEPT_LANGUAGE, "en"))
                .andExpect(jsonPath("$.collection.description").value("The first capsule. Basics that are anything but basic."))
                .andExpect(jsonPath("$.products[0].slug").value("mindset-polo-blanc"))
                .andExpect(jsonPath("$.products.length()").value(10));
        mvc.perform(get("/api/v1/catalog/facets"))
                .andExpect(jsonPath("$.colors.length()").value(10))
                .andExpect(jsonPath("$.sizes[0].label").value("UNIQUE"))
                .andExpect(jsonPath("$.sizes[1].label").value("XS"));
    }

    @Test
    void homeAggregatesHeroCollectionsExclusivesAndPhilosophy() throws Exception {
        mvc.perform(get("/api/v1/home").header(HttpHeaders.ACCEPT_LANGUAGE, "en"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.hero.type").value("IMAGE"))
                .andExpect(jsonPath("$.hero.mediaUrl").value("/brand/hero.webp"))
                .andExpect(jsonPath("$.collections.length()").value(3))
                .andExpect(jsonPath("$.exclusives[*].exclusive", everyItem(org.hamcrest.Matchers.is(true))))
                .andExpect(jsonPath("$.exclusives.length()").value(8))
                .andExpect(jsonPath("$.latest.length()").value(8))
                .andExpect(jsonPath("$.philosophy.body", containsString("mindset")));
        mvc.perform(get("/api/v1/content/mindset"))
                .andExpect(jsonPath("$.blocks[0].type").value("HERO"))
                .andExpect(jsonPath("$.blocks[1].attribution").value("Malick Zan"));
        // V12 : coordonnées de la page CONTACT, publiques et modifiables en back-office
        mvc.perform(get("/api/v1/content/settings"))
                .andExpect(jsonPath("$['contact.name']").value("Malick Zan"))
                .andExpect(jsonPath("$['contact.phone']").value("+226 64 28 72 23"))
                .andExpect(jsonPath("$['contact.areas']").value("Ouaga 2000,Zone 1"));
    }

    @Test
    void publicReadsAreCacheableWithEtag() throws Exception {
        MvcResult first = mvc.perform(get("/api/v1/catalog/categories"))
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, containsString("max-age=60")))
                .andExpect(header().string(HttpHeaders.VARY, containsString("Accept-Language")))
                .andExpect(header().exists(HttpHeaders.ETAG))
                .andReturn();
        String etag = first.getResponse().getHeader(HttpHeaders.ETAG);
        mvc.perform(get("/api/v1/catalog/categories").header(HttpHeaders.IF_NONE_MATCH, etag))
                .andExpect(status().isNotModified());
    }

    @Test
    void demoAdminCanLogIn() throws Exception {
        mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"admin@notclassic.local\",\"password\":\"NotClassic-Admin-2026\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user.role").value("ADMIN"));
    }
}
