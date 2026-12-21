package com.shivai.memory;
public class LiveWorkQueueTest {
    static void check(boolean p){if(!p)throw new AssertionError();}
    public static void main(String[] args)throws Exception{
        LiveWorkQueue<Integer> q=new LiveWorkQueue<>(2,i->i);
        check(q.offer(1));check(q.offer(2));check(!q.offer(0));check(q.offer(3));
        check(q.size()==2&&q.poll(1)==3&&q.poll(1)==2&&q.poll(1)==null);
        check(q.offer(1));check(!q.offer(1));q.seal();check(q.poll(1)==null&&!q.offer(4));
        LiveWorkQueue<String> fifo=new LiveWorkQueue<>(2,s->0);check(fifo.offer("a")&&fifo.offer("b")&&!fifo.offer("c"));check(fifo.poll(1).equals("a"));
        System.out.println("PASS: bounded live priority, FIFO and stop behavior");
    }
}
