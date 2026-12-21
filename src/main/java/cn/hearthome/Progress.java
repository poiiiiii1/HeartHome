package cn.hearthome;

/** One fresh sneak press per 20 server ticks. Extra presses never carry over. */
final class Progress {
    enum Step { READY, RUNNING, BEAT, MISSED, CHOOSE, WAITING, TIMEOUT }
    private final int totalTicks,desireTicks;
    private int readyTicks,choiceTicks,window;
    private boolean pressed;
    private volatile int elapsed;
    Progress(int totalTicks,int desireTicks,int readyTicks,int choiceTicks) {
        if (totalTicks<20 || totalTicks%20!=0 || desireTicks<=0 || desireTicks>totalTicks
                || readyTicks<0 || choiceTicks<=0) throw new IllegalArgumentException("duration");
        this.totalTicks=totalTicks;
        this.desireTicks=desireTicks;
        this.readyTicks=readyTicks;
        this.choiceTicks=choiceTicks;
    }
    static boolean behind(double dx,double dz,double yaw,double minimumCosine) {
        double length=Math.hypot(dx,dz);
        double angle=Math.toRadians(yaw);
        return length>=0.35 && (dx*Math.sin(angle)-dz*Math.cos(angle))>=minimumCosine*length;
    }
    static boolean onBed(boolean bed,boolean standing,double height) {
        return bed && standing && Math.abs(height-9.0/16.0)<0.015;
    }
    boolean press() {
        if (readyTicks>0 || complete()) return false;
        pressed=true;
        return true;
    }
    Step advance() {
        if (readyTicks>0) {
            readyTicks-=2;
            return readyTicks>0?Step.READY:Step.RUNNING;
        }
        if (complete()) {
            choiceTicks-=2;
            return choiceTicks>0?Step.WAITING:Step.TIMEOUT;
        }
        window+=2;
        if (window<20) return Step.RUNNING;
        if (!pressed) return Step.MISSED;
        window=0;
        pressed=false;
        elapsed+=20;
        return complete()?Step.CHOOSE:Step.BEAT;
    }
    boolean complete() { return elapsed>=totalTicks; }
    int percent() { return elapsed*100/totalTicks; }
    int desire() { return Math.min(100,elapsed*100/desireTicks); }
    double fraction() { return (double)elapsed/totalTicks; }
    int remaining() { return (totalTicks-elapsed+19)/20; }
    int seconds() { return elapsed/20; }
    boolean pressed() { return pressed; }
    int preparation() { return (readyTicks+19)/20; }
    int choiceLeft() { return (choiceTicks+19)/20; }
}
