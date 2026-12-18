package cn.purelaunch;

interface IPower {
    boolean applyExemption(boolean enable) = 1;
    int networkLimit(int uid, int action) = 2;
    void destroy() = 16777114;
}
