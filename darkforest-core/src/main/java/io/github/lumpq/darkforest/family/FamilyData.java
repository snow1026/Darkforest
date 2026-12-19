package io.github.lumpq.darkforest.family;

import java.util.List;

public record FamilyData(
        String familyName,
        String leader,
        List<String> members,
        String prefix,
        String description,
        int maxMembers
) {
    public FamilyData {
        leader = leader == null || leader.isBlank() ? null : leader;
        members = members == null ? List.of() : List.copyOf(members);
        prefix = prefix == null ? "" : prefix;
        description = description == null ? "" : description;
    }

    public int participantCount() {
        return members.size() + (leader == null ? 0 : 1);
    }

    public boolean contains(String userName) {
        if (userName == null) return false;
        if (leader != null && leader.equalsIgnoreCase(userName)) return true;
        return members.stream().anyMatch(member -> member.equalsIgnoreCase(userName));
    }

    public FamilyData withLeadership(String nextLeader, List<String> nextMembers) {
        return new FamilyData(familyName, nextLeader, nextMembers, prefix, description, maxMembers);
    }

    public FamilyData withMembers(List<String> nextMembers) {
        return new FamilyData(familyName, leader, nextMembers, prefix, description, maxMembers);
    }

    public FamilyData withPrefix(String nextPrefix) {
        return new FamilyData(familyName, leader, members, nextPrefix, description, maxMembers);
    }

    public FamilyData withDescription(String nextDescription) {
        return new FamilyData(familyName, leader, members, prefix, nextDescription, maxMembers);
    }

    public FamilyData withMaxMembers(int nextMaxMembers) {
        return new FamilyData(familyName, leader, members, prefix, description, nextMaxMembers);
    }
}
