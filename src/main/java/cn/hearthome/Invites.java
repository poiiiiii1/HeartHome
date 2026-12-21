package cn.hearthome;

import java.util.*;
import static cn.hearthome.Family.*;

final class Invites {
    record Invite(Kind kind,UUID actor,UUID target,UUID partner,long end,Set<UUID> agreed) {
        List<UUID> members() { return partner==null ? List.of(actor,target) : List.of(actor,target,partner); }
        boolean waiting(UUID id) { return members().contains(id) && !agreed.contains(id); }
    }
    final Map<UUID,Invite> pending=new HashMap<>();
    private final Map<UUID,Long> gaps=new HashMap<>();
    Invite create(Kind kind,UUID a,UUID b,UUID spouse,long now,long ttl,long gap) {
        check((kind==Kind.ADOPT)==(spouse!=null),"changed");
        Invite i=new Invite(kind,a,b,spouse,now+ttl,new HashSet<>(Set.of(a)));
        check(new HashSet<>(i.members()).size()==i.members().size(),"self");
        check(i.members().stream().noneMatch(pending::containsKey),"occupied");
        check(gaps.getOrDefault(a,0L)<=now,"gap");
        gaps.put(a,now+gap);
        for (UUID id:i.members()) pending.put(id,i);
        return i;
    }
    boolean approve(Invite i,UUID id,long now) {
        check(pending.get(id)==i && i.end()>now && i.waiting(id),"expired");
        i.agreed().add(id);
        if (!i.agreed().containsAll(i.members())) return false;
        remove(i);
        return true;
    }
    void remove(Invite i) { for (UUID id:i.members()) pending.remove(id,i); }
    List<Invite> expired(long now) {
        gaps.values().removeIf(t->t<=now);
        return pending.values().stream().distinct().filter(i->i.end()<=now).toList();
    }
}
