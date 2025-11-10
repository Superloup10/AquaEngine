#!/usr/bin/env sh

shaderc shaders/triangle.vert -o shaders/triangle.vert.spv
shaderc shaders/triangle.frag -o shaders/triangle.frag.spv
