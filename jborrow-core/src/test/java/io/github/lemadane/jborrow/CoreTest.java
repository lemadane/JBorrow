package io.github.lemadane.jborrow;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
class CoreTest {
    @Test void movePreservesIdentity() { Object a=new Object(); assertSame(a,JBorrow.move(a)); }
    @Test void closesInReverseOrder() throws Exception {
        List<Integer> order=new ArrayList<>();
        JBorrow.scope(s->{s.own(()->order.add(1));s.own(()->order.add(2));});
        assertEquals(List.of(2,1),order);
    }
    @Test void retainsPrimaryAndSuppressedFailures() {
        var body=new Exception("body"); var first=new Exception("last acquired"); var second=new Exception("first acquired");
        var thrown=assertThrows(Exception.class,()->JBorrow.scope(s->{
            s.own(()->{throw second;});s.own(()->{throw first;});throw body;
        }));
        assertSame(body,thrown);assertSame(first,thrown.getSuppressed()[0]);assertSame(second,first.getSuppressed()[0]);
    }
    @Test void cleanupContinuesAfterError() {
        List<Integer> closed=new ArrayList<>(); var failure=new AssertionError("failure");
        assertSame(failure,assertThrows(AssertionError.class,()->JBorrow.scope(s->{
            s.own(()->closed.add(1));s.own(()->{throw failure;});
        })));
        assertEquals(List.of(1),closed);
    }
    @Test void registrationAndCloseAreChecked() throws Exception {
        var s=new ResourceScope(); AutoCloseable r=()->{};s.own(r);
        assertThrows(IllegalArgumentException.class,()->s.own(r));s.close();s.close();
        assertThrows(IllegalStateException.class,()->s.own(()->{}));
    }
    @SuppressWarnings("unchecked")
    private static <E extends Throwable> void sneakyThrow(Throwable failure) throws E { throw (E)failure; }

    @Test void unusualThrowableIsPreservedAndRemainingResourcesClose() {
        var failure=new Throwable("foreign bytecode throwable");
        List<Integer> order=new ArrayList<>();
        Throwable actual=assertThrows(Throwable.class,()->JBorrow.scope(s->{
            s.own(()->order.add(1));
            s.own(()->CoreTest.<RuntimeException>sneakyThrow(failure));
        }));
        assertSame(failure,actual);assertEquals(List.of(1),order);
    }
    @Test void repeatedThrowableDoesNotSuppressItself() {
        var same=new Exception("same");
        assertSame(same,assertThrows(Exception.class,()->JBorrow.scope(s->{s.own(()->{throw same;});s.own(()->{throw same;});})));
    }
}
