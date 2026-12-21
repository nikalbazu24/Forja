#include "llm_core.h"
#include <fstream>
#include <iostream>
#include <sstream>
int main(int argc, char **argv) {
    if (argc != 3) return 2;
    std::ifstream input(argv[2]);
    std::ostringstream buffer;
    buffer << input.rdbuf();
    if (!input) return 3;
    const auto prompt = buffer.str();
    const auto first = forja::classify(argv[1], prompt, "Quiero una rutina de entrenamiento.", 4, 60000);
    std::cout << "Routine classification: " << first << "\n";
    if (first != "ROUTINE") return 4;
    const auto second = forja::classify(argv[1], prompt, "Hola, buenos días.", 4, 60000);
    std::cout << "Greeting classification: " << second << "\n";
    return second == "GREETING" ? 0 : 5;
}
