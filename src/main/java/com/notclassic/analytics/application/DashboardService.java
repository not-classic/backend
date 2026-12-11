package com.notclassic.analytics.application;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;

/**
 * Tableau de bord du back-office (EF-43). Module de lecture pure (côté « requête ») : agrégats SQL en lecture seule
 * sur les tables des autres modules, sans passer par leurs repositories ni modifier quoi que ce soit.
 * Le chiffre d'affaires ne compte que les commandes payées ou confirmées, en XOF (devise principale).
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class DashboardService {

    /** Statuts qui valent vente : paiement confirmé ou commande confirmée (paiement à la livraison). */
    static final String SOLD = "('PAYEE','CONFIRMEE','EN_PRODUCTION','PRETE','EXPEDIEE','LIVREE')";

    private final NamedParameterJdbcTemplate jdbc;
    private final Clock clock;

    public record Kpis(long revenue, long orders, long averageBasket, long pendingOrders, long creations,
                       long savedCreations, long newCustomers, long communityJoins) {
    }

    public record DayValue(LocalDate day, long value) {
    }

    public record LabelValue(String label, long value) {
    }

    public record StockAlert(String product, String sku, String color, String size, int available, int threshold) {
    }

    public record CatalogRecap(long activeProducts, long draftProducts, long variants, long stockUnits,
                               long stockValue, long designs, long mediaFiles, long mediaBytes) {
    }

    public record RecentCreation(String id, String garment, String previewUrl, long price, String createdAt) {
    }

    /** OUR EVENTS : événements publiés à venir, billets vendus, remplissage du prochain événement. */
    public record EventsRecap(long upcoming, long ticketsSold, long ticketRevenue, String nextTitle, String nextStartsAt,
                              long nextSold, long nextCapacity) {
    }

    public record Dashboard(LocalDate from, LocalDate to, int days, String currency, Kpis current, Kpis previous,
                            List<DayValue> revenueByDay, List<DayValue> creationsByDay,
                            List<LabelValue> ordersByStatus, List<LabelValue> topProducts,
                            List<LabelValue> topDesigns, List<LabelValue> zones, List<LabelValue> garments,
                            List<StockAlert> stockAlerts, CatalogRecap catalog, List<RecentCreation> recentCreations,
                            EventsRecap events) {
    }

    public Dashboard dashboard(int days) {
        LocalDate to = LocalDate.now(clock.withZone(ZoneOffset.UTC));
        LocalDate from = to.minusDays(days - 1L);
        LocalDate prevFrom = from.minusDays(days);
        return new Dashboard(from, to, days, "XOF",
                kpis(from, to), kpis(prevFrom, from.minusDays(1)),
                revenueByDay(from, to), creationsByDay(from, to),
                ordersByStatus(from, to), topProducts(from, to), topDesigns(from, to), zones(from, to),
                garments(from, to), stockAlerts(), catalog(), recentCreations(), events());
    }

    /** Ventes sur une période libre (contrat : GET /admin/stats/sales?from=&to=). */
    public List<DayValue> sales(LocalDate from, LocalDate to) {
        return revenueByDay(from, to);
    }

    // ---------- Requêtes ----------

    private MapSqlParameterSource range(LocalDate from, LocalDate to) {
        // Bornes en UTC : [from 00:00, to + 1 jour 00:00[
        return new MapSqlParameterSource()
                .addValue("from", from.atStartOfDay().atOffset(ZoneOffset.UTC))
                .addValue("to", to.plusDays(1).atStartOfDay().atOffset(ZoneOffset.UTC))
                .addValue("fromDay", from)
                .addValue("toDay", to);
    }

    private Kpis kpis(LocalDate from, LocalDate to) {
        MapSqlParameterSource p = range(from, to);
        return jdbc.queryForObject("""
                select
                  (select coalesce(sum(total_minor), 0) from customer_order
                     where status in %s and currency = 'XOF'
                       and coalesce(paid_at, created_at) >= :from and coalesce(paid_at, created_at) < :to) as revenue,
                  (select count(*) from customer_order
                     where status in %s and coalesce(paid_at, created_at) >= :from and coalesce(paid_at, created_at) < :to) as orders,
                  (select count(*) from customer_order where status = 'EN_ATTENTE_PAIEMENT') as pending,
                  (select count(*) from customization where created_at >= :from and created_at < :to) as creations,
                  (select count(*) from customization where saved and created_at >= :from and created_at < :to) as saved,
                  (select count(*) from app_user where role = 'CUSTOMER' and created_at >= :from and created_at < :to) as customers,
                  (select count(*) from community_join_event where clicked_at >= :from and clicked_at < :to) as joins
                """.formatted(SOLD, SOLD), p, (rs, i) -> {
            long revenue = rs.getLong("revenue");
            long orders = rs.getLong("orders");
            return new Kpis(revenue, orders, orders == 0 ? 0 : Math.round((double) revenue / orders),
                    rs.getLong("pending"), rs.getLong("creations"), rs.getLong("saved"),
                    rs.getLong("customers"), rs.getLong("joins"));
        });
    }

    private List<DayValue> revenueByDay(LocalDate from, LocalDate to) {
        return jdbc.query("""
                select d::date as day, coalesce(sum(o.total_minor), 0) as value
                from generate_series(cast(:fromDay as date), cast(:toDay as date), interval '1 day') d
                left join customer_order o
                  on o.status in %s and o.currency = 'XOF'
                 and (coalesce(o.paid_at, o.created_at) at time zone 'UTC')::date = d::date
                group by d order by d
                """.formatted(SOLD), range(from, to),
                (rs, i) -> new DayValue(rs.getObject("day", LocalDate.class), rs.getLong("value")));
    }

    private List<DayValue> creationsByDay(LocalDate from, LocalDate to) {
        return jdbc.query("""
                select d::date as day, count(c.id) as value
                from generate_series(cast(:fromDay as date), cast(:toDay as date), interval '1 day') d
                left join customization c on (c.created_at at time zone 'UTC')::date = d::date
                group by d order by d
                """, range(from, to),
                (rs, i) -> new DayValue(rs.getObject("day", LocalDate.class), rs.getLong("value")));
    }

    private List<LabelValue> ordersByStatus(LocalDate from, LocalDate to) {
        return labelValues("""
                select status as label, count(*) as value from customer_order
                where created_at >= :from and created_at < :to
                group by status order by value desc
                """, range(from, to));
    }

    private List<LabelValue> topProducts(LocalDate from, LocalDate to) {
        return labelValues("""
                select i.product_name_snapshot as label, sum(i.quantity) as value
                from order_item i join customer_order o on o.id = i.order_id
                where o.status in %s and coalesce(o.paid_at, o.created_at) >= :from and coalesce(o.paid_at, o.created_at) < :to
                group by i.product_name_snapshot order by value desc, label limit 8
                """.formatted(SOLD), range(from, to));
    }

    private List<LabelValue> topDesigns(LocalDate from, LocalDate to) {
        return labelValues("""
                select coalesce(d.name ->> 'fr', d.name ->> 'en') as label, count(*) as value
                from design_placement p join design d on d.id = p.design_id
                join customization c on c.id = p.customization_id
                where c.created_at >= :from and c.created_at < :to
                group by label order by value desc, label limit 8
                """, range(from, to));
    }

    private List<LabelValue> zones(LocalDate from, LocalDate to) {
        return labelValues("""
                select z.name->>'fr' as label, count(*) as value
                from design_placement p join print_zone z on z.id = p.print_zone_id
                join customization c on c.id = p.customization_id
                where c.created_at >= :from and c.created_at < :to
                group by z.name->>'fr' order by value desc, label
                """, range(from, to));
    }

    private List<LabelValue> garments(LocalDate from, LocalDate to) {
        return labelValues("""
                select g.name->>'fr' as label, count(*) as value
                from customization c join garment_type g on g.id = c.garment_type_id
                where c.created_at >= :from and c.created_at < :to
                group by g.name->>'fr' order by value desc, label
                """, range(from, to));
    }

    private List<StockAlert> stockAlerts() {
        return jdbc.query("""
                select p.name->>'fr' as product, v.sku, c.name->>'fr' as color, s.label as size,
                       v.stock_quantity - v.reserved_quantity as available, v.low_stock_threshold as threshold
                from product_variant v
                join product p on p.id = v.product_id
                join color c on c.id = v.color_id
                join size s on s.id = v.size_id
                where p.status = 'ACTIVE' and v.active
                  and v.stock_quantity - v.reserved_quantity <= v.low_stock_threshold
                order by available, p.name->>'fr', s.sort_order limit 15
                """, new MapSqlParameterSource(), (rs, i) -> new StockAlert(rs.getString("product"), rs.getString("sku"),
                rs.getString("color"), rs.getString("size"), rs.getInt("available"), rs.getInt("threshold")));
    }

    private CatalogRecap catalog() {
        return jdbc.queryForObject("""
                select
                  (select count(*) from product where status = 'ACTIVE') as active,
                  (select count(*) from product where status = 'DRAFT') as draft,
                  (select count(*) from product_variant where active) as variants,
                  (select coalesce(sum(v.stock_quantity), 0) from product_variant v where v.active) as units,
                  (select coalesce(sum(v.stock_quantity * coalesce(v.price_override_minor, p.base_price_minor)), 0)
                     from product_variant v join product p on p.id = v.product_id
                     where v.active and p.currency = 'XOF') as stock_value,
                  (select count(*) from design where status = 'ACTIVE') as designs,
                  (select count(*) from media_file) as media_files,
                  (select coalesce(sum(size_bytes), 0) from media_file) as media_bytes
                """, new MapSqlParameterSource(), (rs, i) -> new CatalogRecap(rs.getLong("active"), rs.getLong("draft"),
                rs.getLong("variants"), rs.getLong("units"), rs.getLong("stock_value"), rs.getLong("designs"),
                rs.getLong("media_files"), rs.getLong("media_bytes")));
    }

    private List<RecentCreation> recentCreations() {
        return jdbc.query("""
                select c.id, g.name->>'fr' as garment, c.preview_front_url, c.computed_price_minor, c.created_at
                from customization c join garment_type g on g.id = c.garment_type_id
                order by c.created_at desc limit 8
                """, new MapSqlParameterSource(), (rs, i) -> new RecentCreation(rs.getString("id"), rs.getString("garment"),
                rs.getString("preview_front_url"), rs.getLong("computed_price_minor"),
                rs.getObject("created_at", java.time.OffsetDateTime.class).toString()));
    }

    private EventsRecap events() {
        return jdbc.queryForObject("""
                with upcoming as (
                  select e.id, e.title->>'fr' as title, e.starts_at,
                         coalesce(sum(t.sold_quantity), 0) as sold,
                         coalesce(sum(t.quantity) filter (where t.active), 0) as capacity
                  from event e left join event_ticket_tier t on t.event_id = e.id
                  where e.status = 'PUBLISHED' and e.starts_at > now()
                  group by e.id)
                select
                  (select count(*) from upcoming) as upcoming,
                  (select coalesce(sum(sold_quantity), 0) from event_ticket_tier) as sold,
                  (select coalesce(sum(sold_quantity * price_minor), 0) from event_ticket_tier where currency = 'XOF') as revenue,
                  n.title, n.starts_at, coalesce(n.sold, 0) as next_sold, coalesce(n.capacity, 0) as next_capacity
                from (select 1) one
                left join (select * from upcoming order by starts_at limit 1) n on true
                """, new MapSqlParameterSource(), (rs, i) -> {
            java.time.OffsetDateTime next = rs.getObject("starts_at", java.time.OffsetDateTime.class);
            return new EventsRecap(rs.getLong("upcoming"), rs.getLong("sold"), rs.getLong("revenue"),
                    rs.getString("title"), next == null ? null : next.toString(),
                    rs.getLong("next_sold"), rs.getLong("next_capacity"));
        });
    }

    private List<LabelValue> labelValues(String sql, MapSqlParameterSource params) {
        return jdbc.query(sql, params, (rs, i) -> new LabelValue(rs.getString("label"), rs.getLong("value")));
    }
}
