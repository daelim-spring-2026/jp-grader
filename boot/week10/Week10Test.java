package org.example.grader.week10;

import jakarta.persistence.EntityManager;
import jakarta.persistence.FetchType;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToOne;
import jakarta.persistence.metamodel.EntityType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.repository.support.Repositories;
import org.springframework.transaction.annotation.Transactional;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

/**
 * CH10 실전예제 - 쇼핑몰 엔티티를 스프링 부트 + Spring Data JPA 로 옮기기.
 *
 *  - 엔티티는 CH07 까지의 실전예제를 jakarta.persistence 로 바꿔 그대로 옮긴다
 *  - 모든 @ManyToOne · @OneToOne 은 지연 로딩(LAZY)          ← CH08 연관관계 관리
 *  - 주문을 저장하면 주문상품 · 배송도 함께 저장 (cascade)     ← CH08 영속성 전이
 *  - 회원 · 주문 · 상품 Repository (JpaRepository) + 회원 이름 쿼리 메서드
 *
 * 학생 클래스를 import 하지 않는다. 엔티티는 JPA 메타모델에서 이름으로 찾고,
 * 필드는 타입으로 찾는다. 그래서 패키지 · 필드 이름 · 편의 메서드 이름과 무관하다.
 */
@SpringBootTest
@Transactional   // 테스트마다 롤백
class Week10Test {

    private static final String[] ENTITIES =
            {"Member", "Order", "OrderItem", "Item", "Album", "Book", "Movie", "Delivery", "Category"};

    @Autowired EntityManager em;
    @Autowired ApplicationContext ctx;

    // ---------- 도우미 ----------

    private Class<?> entity(String name) {
        for (EntityType<?> e : em.getMetamodel().getEntities()) {
            if (e.getName().equals(name)) return e.getJavaType();
        }
        fail("엔티티 " + name + " 를 찾을 수 없습니다. @Entity 가 붙어 있고 ShopApplication 이 있는 패키지(org.example) 아래에 있는지 확인하세요.");
        return null;
    }

    private static List<Field> fields(Class<?> c) {
        List<Field> list = new ArrayList<>();
        for (Class<?> k = c; k != null && k != Object.class; k = k.getSuperclass()) {
            for (Field f : k.getDeclaredFields()) {
                if (!Modifier.isStatic(f.getModifiers())) list.add(f);
            }
        }
        return list;
    }

    /** owner 에서 타입이 target 인 필드 (단일 참조) */
    private static Field refField(Class<?> owner, Class<?> target) {
        for (Field f : fields(owner)) {
            if (f.getType() == target) { f.setAccessible(true); return f; }
        }
        return null;
    }

    /** owner 에서 원소 타입이 target 인 컬렉션 필드 */
    private static Field collectionField(Class<?> owner, Class<?> target) {
        for (Field f : fields(owner)) {
            if (!Collection.class.isAssignableFrom(f.getType())) continue;
            Type g = f.getGenericType();
            if (g instanceof ParameterizedType p && p.getActualTypeArguments()[0] == target) {
                f.setAccessible(true);
                return f;
            }
        }
        return null;
    }

    private static Object newInstance(Class<?> c) throws Exception {
        Constructor<?> k = c.getDeclaredConstructor();
        k.setAccessible(true);
        return k.newInstance();
    }

    @SuppressWarnings("unchecked")
    private static void addTo(Object owner, Field collection, Object value) throws Exception {
        Collection<Object> col = (Collection<Object>) collection.get(owner);
        if (col == null) {
            col = new ArrayList<>();
            collection.set(owner, col);
        }
        col.add(value);
    }

    /** Item 을 상속한 구체 엔티티 (Book 우선) */
    private Class<?> concreteItem() {
        for (String n : new String[]{"Book", "Album", "Movie"}) {
            for (EntityType<?> e : em.getMetamodel().getEntities()) {
                if (e.getName().equals(n) && !Modifier.isAbstract(e.getJavaType().getModifiers())) return e.getJavaType();
            }
        }
        return entity("Item");
    }

    private long count(String entityName) {
        return em.createQuery("select count(x) from " + entityName + " x", Long.class).getSingleResult();
    }

    // ---------- 채점 ----------

    @Test
    @DisplayName("[CH10] 스프링 부트로 실행되고 실전예제 엔티티 9개가 모두 등록된다 (Member · Order · OrderItem · Item · Album · Book · Movie · Delivery · Category)")
    void entitiesRegistered() {
        List<String> missing = new ArrayList<>();
        for (String n : ENTITIES) {
            boolean found = em.getMetamodel().getEntities().stream().anyMatch(e -> e.getName().equals(n));
            if (!found) missing.add(n);
        }
        assertTrue(missing.isEmpty(), "등록되지 않은 엔티티 : " + missing
                + ". org.example 아래에 있는지, import 가 jakarta.persistence 인지 확인하세요.");
    }

    @Test
    @DisplayName("[CH10] 회원 · 주문 · 상품 Repository 가 있다 (JpaRepository 를 상속한 인터페이스)")
    void repositories() {
        Repositories repos = new Repositories(ctx);
        List<String> missing = new ArrayList<>();
        for (String n : new String[]{"Member", "Order", "Item"}) {
            Class<?> c = entity(n);
            boolean ok = repos.hasRepositoryFor(c)
                    && repos.getRepositoryInformationFor(c)
                            .map(i -> JpaRepository.class.isAssignableFrom(i.getRepositoryInterface()))
                            .orElse(false);
            if (!ok) missing.add(n + "Repository");
        }
        assertTrue(missing.isEmpty(), "없는 Repository : " + missing
                + ". 예) public interface MemberRepository extends JpaRepository<Member, Long> {}");
    }

    @Test
    @DisplayName("[CH10] 모든 @ManyToOne · @OneToOne 이 지연 로딩(LAZY)이다")
    void allLazy() {
        List<String> eager = new ArrayList<>();
        for (String n : new String[]{"Member", "Order", "OrderItem", "Item", "Delivery", "Category"}) {
            for (Field f : fields(entity(n))) {
                ManyToOne m = f.getAnnotation(ManyToOne.class);
                OneToOne o = f.getAnnotation(OneToOne.class);
                if (m != null && m.fetch() != FetchType.LAZY) eager.add(n + "." + f.getName() + " (@ManyToOne)");
                if (o != null && o.fetch() != FetchType.LAZY) eager.add(n + "." + f.getName() + " (@OneToOne)");
            }
        }
        assertTrue(eager.isEmpty(), "즉시 로딩(EAGER)인 연관관계 : " + eager
                + ". @ManyToOne · @OneToOne 의 기본값은 EAGER 이므로 fetch = FetchType.LAZY 를 직접 적어야 합니다.");
    }

    @Test
    @DisplayName("[CH10] 주문만 저장해도 주문상품 · 배송이 함께 저장된다 (영속성 전이 cascade)")
    void cascadeOnOrder() throws Exception {
        Class<?> memberC = entity("Member"), orderC = entity("Order"), orderItemC = entity("OrderItem"),
                deliveryC = entity("Delivery"), itemC = entity("Item");

        Field orderItems = collectionField(orderC, orderItemC);
        Field orderDelivery = refField(orderC, deliveryC);
        Field orderItemOrder = refField(orderItemC, orderC);
        if (orderItems == null || orderDelivery == null || orderItemOrder == null) {
            fail("Order 의 주문상품 목록(List<OrderItem>) · 배송(Delivery) 필드, 또는 OrderItem 의 주문(Order) 필드를 찾을 수 없습니다.");
        }

        // 회원 · 상품은 cascade 대상이 아니므로 먼저 저장해 둔다
        Object member = newInstance(memberC);
        em.persist(member);
        Object item = newInstance(concreteItem());
        em.persist(item);

        Object order = newInstance(orderC);
        Field orderMember = refField(orderC, memberC);
        if (orderMember != null) orderMember.set(order, member);

        Object orderItem = newInstance(orderItemC);
        orderItemOrder.set(orderItem, order);
        Field orderItemItem = refField(orderItemC, itemC);
        if (orderItemItem != null) orderItemItem.set(orderItem, item);
        addTo(order, orderItems, orderItem);

        Object delivery = newInstance(deliveryC);
        orderDelivery.set(order, delivery);
        Field deliveryOrder = refField(deliveryC, orderC);
        if (deliveryOrder != null) deliveryOrder.set(delivery, order);

        try {
            em.persist(order);   // 주문만 persist
            em.flush();
        } catch (RuntimeException e) {
            fail("주문만 저장했더니 오류가 났습니다 : " + e.getClass().getSimpleName()
                    + ". Order 의 배송(delivery) · 주문상품(orderItems) 에 cascade = CascadeType.ALL 을 거세요.");
        }
        em.clear();

        long items = count("OrderItem");
        long deliveries = count("Delivery");
        assertTrue(items == 1 && deliveries == 1,
                "주문만 저장했을 때 주문상품 " + items + "건 · 배송 " + deliveries + "건이 저장됐습니다 (둘 다 1건이어야 함). "
                        + "Order 의 orderItems · delivery 에 cascade = CascadeType.ALL 을 거세요.");
    }

    @Test
    @DisplayName("[CH10] MemberRepository 에 쿼리 메서드 findByName(String) 이 있고 이름으로 회원을 찾는다")
    void findByName() throws Exception {
        Class<?> memberC = entity("Member");
        Repositories repos = new Repositories(ctx);
        Optional<Object> repo = repos.getRepositoryFor(memberC);
        if (repo.isEmpty()) fail("MemberRepository 가 없습니다.");

        Class<?> iface = repos.getRepositoryInformationFor(memberC).orElseThrow().getRepositoryInterface();
        Method m;
        try {
            m = iface.getMethod("findByName", String.class);
        } catch (NoSuchMethodException e) {
            fail("MemberRepository 에 findByName(String name) 이 없습니다. 예) List<Member> findByName(String name);");
            return;
        }

        Field name = null;
        for (Field f : fields(memberC)) {
            if (f.getName().equals("name") && f.getType() == String.class) { name = f; break; }
        }
        if (name == null) fail("Member 에 String name 필드가 없습니다 (실전예제 요구사항 : 회원 이름).");
        name.setAccessible(true);

        String target = "grader-" + System.nanoTime();
        Object member = newInstance(memberC);
        name.set(member, target);
        em.persist(member);
        Object other = newInstance(memberC);
        name.set(other, target + "-other");
        em.persist(other);
        em.flush();
        em.clear();

        Object result = m.invoke(repo.get(), target);
        int found;
        if (result == null) found = 0;
        else if (result instanceof Collection<?> c) found = c.size();
        else if (result instanceof Optional<?> o) found = o.isPresent() ? 1 : 0;
        else found = 1;
        assertTrue(found == 1, "findByName(\"" + target + "\") 결과가 " + found + "건입니다 (1건이어야 함).");
    }
}
