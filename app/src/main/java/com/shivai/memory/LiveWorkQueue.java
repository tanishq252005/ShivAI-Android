package com.shivai.memory;

import java.util.*;


/** Bounded, priority-aware queue. An evicted item is never marked processed:
 * the caller retains its input for a later explicit refinement.
 * Equal priorities remain FIFO; accepted work is never duplicated. */
final class LiveWorkQueue<T> {
    private final int capacity;
    interface Priority<T>{int score(T value);}
    private final Priority<T> priority;
    private final List<T> items=new ArrayList<>();
    private boolean sealed;
    LiveWorkQueue(int capacity,Priority<T> priority){
        if(capacity<1)throw new IllegalArgumentException("capacity");
        this.capacity=capacity;this.priority=priority;
    }
    synchronized boolean offer(T item){
        if(sealed||item==null||items.contains(item))return false;
        if(items.size()==capacity){
            int lowest=0;
            for(int i=1;i<items.size();i++)if(priority.score(items.get(i))<priority.score(items.get(lowest)))lowest=i;
            if(priority.score(item)<=priority.score(items.get(lowest)))return false;
            items.remove(lowest);
        }
        items.add(item);notifyAll();return true;
    }
    synchronized T poll(long timeout)throws InterruptedException{
        if(items.isEmpty()&&!sealed)wait(timeout);
        if(items.isEmpty()||sealed)return null;
        int best=0;for(int i=1;i<items.size();i++)if(priority.score(items.get(i))>priority.score(items.get(best)))best=i;
        return items.remove(best);
    }
    synchronized int size(){return items.size();}
    synchronized void seal(){sealed=true;items.clear();notifyAll();}
}
