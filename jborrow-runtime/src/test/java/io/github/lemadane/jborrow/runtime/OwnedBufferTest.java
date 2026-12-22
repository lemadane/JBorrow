package io.github.lemadane.jborrow.runtime;
import org.junit.jupiter.api.Test;
import java.util.concurrent.atomic.AtomicReference;
import static org.junit.jupiter.api.Assertions.*;
class OwnedBufferTest {
    @Test void readersExcludeWriterAndMove() {
        var owner=OwnedBuffer.allocate(4);
        try(var a=owner.borrow();var b=owner.borrow()) {
            assertEquals(4,a.size());assertEquals(0,b.get(0));
            assertThrows(IllegalStateException.class,owner::borrowMut);
            assertThrows(IllegalStateException.class,owner::move);
        }
        try(var writer=owner.borrowMut()){writer.set(0,(byte)7);}
        try(var reader=owner.borrow()){assertEquals(7,reader.get(0));}
    }
    @Test void exclusiveHandleAndClosedHandleChecks() {
        var owner=OwnedBuffer.allocate(1);var writer=owner.borrowMut();
        assertThrows(IllegalStateException.class,owner::borrow);
        assertThrows(IllegalStateException.class,owner::borrowMut);
        writer.close();writer.close();assertThrows(IllegalStateException.class,()->writer.set(0,(byte)2));
        var reader=owner.borrow();reader.close();reader.close();assertThrows(IllegalStateException.class,()->reader.get(0));
    }
    @Test void movesWithoutLeavingUsableOwner() {
        var owner=OwnedBuffer.copyOf(new byte[]{3});var next=owner.move();
        assertThrows(IllegalStateException.class,owner::borrow);assertThrows(IllegalStateException.class,owner::move);
        try(var r=next.borrow()){assertEquals(3,r.get(0));}
    }
    @Test void inputArrayCannotAliasStorage() {
        byte[] input={1};var owner=OwnedBuffer.copyOf(input);input[0]=9;
        try(var r=owner.borrow()){assertEquals(1,r.get(0));}
    }
    @Test void virtualAndPlatformThreadsCannotUseHandles() throws Exception {
        var owner=OwnedBuffer.allocate(1);
        try(var reader=owner.borrow()) {
            for(boolean virtual:new boolean[]{false,true}) {
                var failure=new AtomicReference<Throwable>();
                Runnable action=()->{try{reader.get(0);}catch(Throwable e){failure.set(e);}};
                Thread t=virtual?Thread.startVirtualThread(action):new Thread(action);
                if(!virtual)t.start();t.join();assertInstanceOf(IllegalStateException.class,failure.get());
            }
        }
    }
}
