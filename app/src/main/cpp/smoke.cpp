#include "llm_core.h"
#include <chrono>
#include <filesystem>
#include <fstream>
#include <iostream>
#include <sstream>
#include <vector>
#include <algorithm>
static std::string rd(const std::filesystem::path & p) { std::ifstream f(p); std::ostringstream b; b << f.rdbuf(); return b.str(); }
int main(int argc, char ** argv) {
    const std::filesystem::path dir = argv[2]; const std::string router = rd(argv[3]);
    std::vector<std::filesystem::path> files; for (auto & e : std::filesystem::directory_iterator(dir)) if (e.path().extension() == ".msg") files.push_back(e.path());
    std::sort(files.begin(), files.end()); int ok = 0, nt = 0;
    for (auto & f : files) {
        const bool topic = f.stem().string()[0] == 't'; auto g = f, s = f, x = f; g.replace_extension(".gram"); s.replace_extension(".sys"); x.replace_extension(".esp");
        const auto t0 = std::chrono::steady_clock::now();
        const auto out = forja::classify(argv[1], topic ? router : rd(s), rd(f), 4, 60000, nullptr, topic ? std::string() : rd(g));
        const auto ms = std::chrono::duration_cast<std::chrono::milliseconds>(std::chrono::steady_clock::now() - t0).count();
        if (topic) { nt++; ok += out == rd(x); }
        std::cout << f.stem().string() << "\t" << ms << " ms\t" << (out.empty() ? "(VACIO)" : out) << "\t" << (topic ? "esperado " + rd(x) + ": " : "") << rd(f).substr(0, 120) << std::endl;
    }
    std::cout << "TEMAS DEL MODELO " << ok << "/" << nt << std::endl;
}
