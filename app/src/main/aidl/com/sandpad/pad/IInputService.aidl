package com.sandpad.pad;

interface IInputService {
    void destroy() = 16777114;
    oneway void gesture(in float[] xs, in float[] ys, in long[] times) = 1;
}
