package io.github.lumpq.darkforest.core.council;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class VoteTest {
    private static final List<String> VOTERS = List.of("Leader", "Ann", "Bob", "Cid");

    private static Vote vote(int options, Object... ballots) {
        Vote vote = new Vote();
        for (int i = 0; i < options; i++) vote.options.add(new Vote.Option("선택 " + i, "t" + i));
        for (int i = 0; i < ballots.length; i += 2) vote.ballots.put(Vote.key((String) ballots[i]), (Integer) ballots[i + 1]);
        return vote;
    }

    @Test
    void yesNoNeedsQuorumAndMajority() {
        assertEquals("quorum", vote(2, "Ann", 0).tally(VOTERS, 50, 60, 1, "Leader").reason());
        assertTrue(vote(2, "Ann", 0, "Bob", 0).tally(VOTERS, 50, 60, 1, "Leader").passed());
        assertEquals("rejected", vote(2, "Ann", 0, "Bob", 1).tally(VOTERS, 50, 60, 1, "Leader").reason());
        assertTrue(vote(2, "Ann", 0, "Bob", 0, "Cid", 0, "Leader", 1).tally(VOTERS, 75, 75, 1, null).passed(), "경계값은 통과");
        assertEquals("quorum", vote(2).tally(VOTERS, 0, 0, 1, null).reason());
    }

    @Test
    void pluralityBreaksTieWithLeader() {
        assertEquals(List.of(1), vote(3, "Ann", 1, "Bob", 1, "Cid", 0).tally(VOTERS, 50, 0, 1, "Leader").winners());
        assertEquals("tie", vote(3, "Ann", 1, "Bob", 0).tally(VOTERS, 50, 0, 1, "Leader").reason());
        assertEquals(List.of(2), vote(3, "Ann", 1, "Bob", 1, "Cid", 2, "Leader", 2).tally(VOTERS, 50, 0, 1, "Leader").winners());
        assertEquals("tie", vote(3, "Ann", 1, "Bob", 1, "Cid", 2, "Leader", 2).tally(VOTERS, 50, 0, 1, null).reason());
        assertEquals(List.of(1, 2), vote(3, "Ann", 1, "Bob", 1, "Cid", 2).tally(VOTERS, 50, 0, 2, null).winners());
    }

    @Test
    void ignoresPeopleWhoLeft() {
        Vote vote = vote(2, "Gone", 0, "Ann", 1, "Bob", 1);
        assertEquals(0, vote.count(0, VOTERS));
        assertEquals(2, vote.voted(VOTERS));
        assertEquals("rejected", vote.tally(VOTERS, 50, 50, 1, null).reason());
    }

    @Test
    void boardTextKeepsTimesAndEscapesNames() {
        assertEquals("💀 A\\_b 👑 — <t:100:R> 접속 가능", FamilyBoard.text("💀 <player><role> — <time> 접속 가능", "player", "A_b", "role", " 👑", "time", "<t:100:R>"));
    }
}
