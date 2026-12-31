package dev.chunkprogression;

/** Thread-local attribution for all block changes inside a player's mining operation. */
public final class MiningScope<T> {
    private final ThreadLocal<T> actor=new ThreadLocal<>();
    public T current(){return actor.get();}
    public T enter(T next){T previous=actor.get();actor.set(next);return previous;}
    public void restore(T previous){if(previous==null)actor.remove();else actor.set(previous);}
}
