package io.github.lumpq.darkforest.core.family;

import java.util.List;

public record FamilyData(
        String familyName,
        String leader,
        List<String> members,
        String prefix,
        String description,
        int maxMembers,
        String discordCategoryId,
        String discordTextChannelId,
        String discordVoiceChannelId,
        FamilySpawn spawn
) {
    public FamilyData {
        leader = leader == null || leader.isBlank() ? null : leader;
        members = members == null ? List.of() : List.copyOf(members);
        prefix = prefix == null ? "" : prefix;
        description = description == null ? "" : description;
        discordCategoryId = discordCategoryId == null ? "" : discordCategoryId;
        discordTextChannelId = discordTextChannelId == null ? "" : discordTextChannelId;
        discordVoiceChannelId = discordVoiceChannelId == null ? "" : discordVoiceChannelId;
    }

    public FamilyData(String familyName, String leader, List<String> members, String prefix,
                      String description, int maxMembers) {
        this(familyName, leader, members, prefix, description, maxMembers, "", "", "", null);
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
        return copy(nextLeader, nextMembers, prefix, description, maxMembers);
    }

    public FamilyData withMembers(List<String> nextMembers) {
        return copy(leader, nextMembers, prefix, description, maxMembers);
    }

    public FamilyData withPrefix(String nextPrefix) {
        return copy(leader, members, nextPrefix, description, maxMembers);
    }

    public FamilyData withDescription(String nextDescription) {
        return copy(leader, members, prefix, nextDescription, maxMembers);
    }

    public FamilyData withMaxMembers(int nextMaxMembers) {
        return copy(leader, members, prefix, description, nextMaxMembers);
    }

    public FamilyData withDiscordChannels(String categoryId, String textChannelId, String voiceChannelId) {
        return new FamilyData(familyName, leader, members, prefix, description, maxMembers,
                categoryId, textChannelId, voiceChannelId, spawn);
    }

    public FamilyData withSpawn(FamilySpawn nextSpawn) {
        return new FamilyData(familyName, leader, members, prefix, description, maxMembers,
                discordCategoryId, discordTextChannelId, discordVoiceChannelId, nextSpawn);
    }

    public boolean isLeader(String userName) {
        return leader != null && leader.equalsIgnoreCase(userName);
    }

    /** 리더가 있으면 맨 앞 */
    public List<String> participants() {
        if (leader == null) return members;
        List<String> all = new java.util.ArrayList<>(members.size() + 1);
        all.add(leader);
        all.addAll(members);
        return all;
    }

    private FamilyData copy(String nextLeader, List<String> nextMembers, String nextPrefix,
                            String nextDescription, int nextMaxMembers) {
        return new FamilyData(familyName, nextLeader, nextMembers, nextPrefix, nextDescription, nextMaxMembers,
                discordCategoryId, discordTextChannelId, discordVoiceChannelId, spawn);
    }
}
