package com.replaymodmcp.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * Chooses which camera-path keyframes go onto one storyboard sheet.
 */
public final class StoryboardPlan {
    public static final class Frame {
        public int index;
        public long timeMs;
        public int timestampMs;
        public CameraKeyframe pose;
    }

    private StoryboardPlan() {}

    public static List<Frame> select(List<CameraKeyframe> positions, List<TimeKeyframe> times, StoryboardRequest request) {
        List<CameraKeyframe> sorted = new ArrayList<CameraKeyframe>();
        if (positions != null) {
            for (CameraKeyframe keyframe : positions) {
                if (keyframe != null && !keyframe.spectator) {
                    sorted.add(keyframe);
                }
            }
        }
        Collections.sort(sorted, new Comparator<CameraKeyframe>() {
            @Override
            public int compare(CameraKeyframe a, CameraKeyframe b) {
                return Long.compare(a.timeMs, b.timeMs);
            }
        });
        if (sorted.isEmpty()) {
            throw new IllegalArgumentException("No position keyframes are available for a storyboard.");
        }

        List<Integer> chosen = new ArrayList<Integer>();
        if (request.indices != null && !request.indices.isEmpty()) {
            for (Integer index : request.indices) {
                if (index == null || index.intValue() < 0 || index.intValue() >= sorted.size()) {
                    throw new IllegalArgumentException("keyframe index " + index + " is outside 0.." + (sorted.size() - 1));
                }
                chosen.add(index);
            }
        } else if (request.timeMs != null && !request.timeMs.isEmpty()) {
            for (Long time : request.timeMs) {
                int found = indexOfTime(sorted, time == null ? -1L : time.longValue());
                if (found < 0) {
                    throw new IllegalArgumentException("No position keyframe at time_ms " + time);
                }
                chosen.add(Integer.valueOf(found));
            }
        } else {
            int count = Math.min(request.maxFrames, sorted.size());
            if (count == 1) {
                chosen.add(Integer.valueOf(0));
            } else {
                for (int i = 0; i < count; i++) {
                    int index = (int) Math.round(i * (sorted.size() - 1) / (double) (count - 1));
                    if (!chosen.contains(Integer.valueOf(index))) {
                        chosen.add(Integer.valueOf(index));
                    }
                }
            }
        }
        if (chosen.size() > 9) {
            throw new IllegalArgumentException("A storyboard can include at most 9 keyframes.");
        }

        List<Frame> frames = new ArrayList<Frame>();
        for (Integer index : chosen) {
            CameraKeyframe pose = sorted.get(index.intValue());
            Frame frame = new Frame();
            frame.index = index.intValue();
            frame.timeMs = pose.timeMs;
            frame.timestampMs = timestampAt(times, pose.timeMs);
            frame.pose = pose;
            frames.add(frame);
        }
        return frames;
    }

    public static int timestampAt(List<TimeKeyframe> times, long pathTimeMs) {
        if (times == null || times.isEmpty()) {
            return (int) pathTimeMs;
        }
        List<TimeKeyframe> sorted = new ArrayList<TimeKeyframe>(times);
        Collections.sort(sorted, new Comparator<TimeKeyframe>() {
            @Override
            public int compare(TimeKeyframe a, TimeKeyframe b) {
                return Long.compare(a.timeMs, b.timeMs);
            }
        });
        TimeKeyframe previous = sorted.get(0);
        if (pathTimeMs <= previous.timeMs) {
            return previous.timestampMs;
        }
        for (int i = 1; i < sorted.size(); i++) {
            TimeKeyframe next = sorted.get(i);
            if (pathTimeMs == next.timeMs) {
                return next.timestampMs;
            }
            if (pathTimeMs < next.timeMs) {
                long span = next.timeMs - previous.timeMs;
                if (span <= 0) {
                    return next.timestampMs;
                }
                double t = (pathTimeMs - previous.timeMs) / (double) span;
                return (int) Math.round(previous.timestampMs + t * (next.timestampMs - previous.timestampMs));
            }
            previous = next;
        }
        return previous.timestampMs;
    }

    private static int indexOfTime(List<CameraKeyframe> sorted, long timeMs) {
        for (int i = 0; i < sorted.size(); i++) {
            if (sorted.get(i).timeMs == timeMs) {
                return i;
            }
        }
        return -1;
    }
}
