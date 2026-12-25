package com.eternal.studystreak

data class Chapter(val cls: Int, val subject: String, val name: String, val no: Int)

/**
 * NCERT chapter list for classes 6 to 12 (Maths, Science, and Physics / Chemistry / Biology from class 11).
 * Science up to class 10 is one book; each chapter is tagged P, C or B so it can count towards a subject.
 * Editions current in the 2026-27 session: the new books for classes 6 to 9 (Ganita Prakash, Ganita Manjari,
 * Curiosity, Exploration) and the rationalised books for classes 10 to 12.
 */
object Ncert {
    private val raw = """
6|Maths|Patterns in Mathematics;Lines and Angles;Number Play;Data Handling and Presentation;Prime Time;Perimeter and Area;Fractions;Playing with Constructions;Symmetry;The Other Side of Zero
6|Science|The Wonderful World of Science@B;Diversity in the Living World@B;Mindful Eating: A Path to a Healthy Body@B;Exploring Magnets@P;Measurement of Length and Motion@P;Materials Around Us@C;Temperature and its Measurement@P;A Journey through States of Water@C;Methods of Separation in Everyday Life@C;Living Creatures: Exploring their Characteristics@B;Nature's Treasures@C;Beyond Earth@P
7|Maths|Large Numbers;Arithmetic Expressions;A Peek Beyond the Point;Expressions Using Letter-Numbers;Parallel and Intersecting Lines;Number Play;A Tale of Three Intersecting Lines;Working with Fractions;Geometric Twins;Operations with Integers;Finding Common Ground;Another Peek Beyond the Point;Connecting the Dots;Constructions and Tilings;Finding the Unknown
7|Science|The Ever-Evolving World of Science@B;Exploring Substances: Acidic, Basic and Neutral@C;Electricity: Circuits and their Components@P;The World of Metals and Non-metals@C;Changes Around Us: Physical and Chemical@C;Adolescence: A Stage of Growth and Change@B;Heat Transfer in Nature@P;Measurement of Time and Motion@P;Life Processes in Animals@B;Life Processes in Plants@B;Light: Shadows and Reflections@P;Earth, Moon and the Sun@P
8|Maths|A Square and a Cube;Power Play;A Story of Numbers;Quadrilaterals;Number Play;We Distribute, Yet Things Multiply;Proportional Reasoning 1;Fractions in Disguise;The Baudhayana Pythagoras Theorem;Proportional Reasoning 2;Exploring Some Geometric Themes;Tales by Dots and Lines;Algebra Play;Area
8|Science|Exploring the Investigative World of Science@B;The Invisible Living World@B;Health: The Ultimate Treasure@B;Electricity: Magnetic and Heating Effects@P;Exploring Forces@P;Pressure, Winds, Storms and Cyclones@P;Particulate Nature of Matter@C;Nature of Matter: Elements, Compounds and Mixtures@C;The Amazing World of Solutes, Solvents and Solutions@C;Light: Mirrors and Lenses@P;Keeping Time with the Skies@P;How Nature Works in Harmony@B;Our Home: Earth, a Unique Life Sustaining Planet@B
9|Maths|Orienting Yourself: The Use of Coordinates;Introduction to Linear Polynomials;The World of Numbers;Exploring Algebraic Identities;I'm Up and Down, and Round and Round;Measuring Space: Perimeter and Area;The Mathematics of Maybe: Introduction to Probability;Predicting What Comes Next: Sequences and Progressions;Propositions and their Converses;How Quantities Combine: Understanding Data;The World of Algorithms;Quadrilaterals;Two Variables, One Line;Math of Space: Surface Area and Volume
9|Science|Entering the World of Secondary Science@B;Cell: The Building Block of Life@B;Tissues in Action@B;Describing Motion Around Us@P;Exploring Mixtures and their Separation@C;How Forces Affect Motion@P;Work, Energy and Simple Machines@P;Journey Inside the Atom@C;Atomic Foundations of Matter@C;Sound Waves: Characteristics and Applications@P;Reproduction: How Life Continues@B;Patterns in Life: Diversity and Classification@B;Earth as a System: Energy, Matter and Life@B
10|Maths|Real Numbers;Polynomials;Pair of Linear Equations in Two Variables;Quadratic Equations;Arithmetic Progressions;Triangles;Coordinate Geometry;Introduction to Trigonometry;Some Applications of Trigonometry;Circles;Areas Related to Circles;Surface Areas and Volumes;Statistics;Probability
10|Science|Chemical Reactions and Equations@C;Acids, Bases and Salts@C;Metals and Non-metals@C;Carbon and Its Compounds@C;Life Processes@B;Control and Coordination@B;How Do Organisms Reproduce@B;Heredity@B;Light: Reflection and Refraction@P;The Human Eye and the Colourful World@P;Electricity@P;Magnetic Effects of Electric Current@P;Our Environment@B
11|Maths|Sets;Relations and Functions;Trigonometric Functions;Complex Numbers and Quadratic Equations;Linear Inequalities;Permutations and Combinations;Binomial Theorem;Sequences and Series;Straight Lines;Conic Sections;Introduction to Three Dimensional Geometry;Limits and Derivatives;Statistics;Probability
11|Physics|Units and Measurements;Motion in a Straight Line;Motion in a Plane;Laws of Motion;Work, Energy and Power;System of Particles and Rotational Motion;Gravitation;Mechanical Properties of Solids;Mechanical Properties of Fluids;Thermal Properties of Matter;Thermodynamics;Kinetic Theory;Oscillations;Waves
11|Chemistry|Some Basic Concepts of Chemistry;Structure of Atom;Classification of Elements and Periodicity in Properties;Chemical Bonding and Molecular Structure;Thermodynamics;Equilibrium;Redox Reactions;Organic Chemistry: Some Basic Principles and Techniques;Hydrocarbons
11|Biology|The Living World;Biological Classification;Plant Kingdom;Animal Kingdom;Morphology of Flowering Plants;Anatomy of Flowering Plants;Structural Organisation in Animals;Cell: The Unit of Life;Biomolecules;Cell Cycle and Cell Division;Photosynthesis in Higher Plants;Respiration in Plants;Plant Growth and Development;Breathing and Exchange of Gases;Body Fluids and Circulation;Excretory Products and Their Elimination;Locomotion and Movement;Neural Control and Coordination;Chemical Coordination and Integration
12|Maths|Relations and Functions;Inverse Trigonometric Functions;Matrices;Determinants;Continuity and Differentiability;Application of Derivatives;Integrals;Application of Integrals;Differential Equations;Vector Algebra;Three Dimensional Geometry;Linear Programming;Probability
12|Physics|Electric Charges and Fields;Electrostatic Potential and Capacitance;Current Electricity;Moving Charges and Magnetism;Magnetism and Matter;Electromagnetic Induction;Alternating Current;Electromagnetic Waves;Ray Optics and Optical Instruments;Wave Optics;Dual Nature of Radiation and Matter;Atoms;Nuclei;Semiconductor Electronics
12|Chemistry|Solutions;Electrochemistry;Chemical Kinetics;The d and f Block Elements;Coordination Compounds;Haloalkanes and Haloarenes;Alcohols, Phenols and Ethers;Aldehydes, Ketones and Carboxylic Acids;Amines;Biomolecules
12|Biology|Sexual Reproduction in Flowering Plants;Human Reproduction;Reproductive Health;Principles of Inheritance and Variation;Molecular Basis of Inheritance;Evolution;Human Health and Disease;Microbes in Human Welfare;Biotechnology: Principles and Processes;Biotechnology and Its Applications;Organisms and Populations;Ecosystem;Biodiversity and Conservation
"""

    val all: List<Chapter> by lazy {
        val out = ArrayList<Chapter>()
        for (line in raw.lines()) {
            if (line.isBlank()) continue
            val parts = line.split("|", limit = 3)
            if (parts.size < 3) continue
            val cls = parts[0].trim().toInt()
            val book = parts[1].trim()
            parts[2].split(";").forEachIndexed { i, item ->
                var name = item.trim()
                var subject = book
                if (book == "Science") {
                    subject = when {
                        name.endsWith("@P") -> "Physics"
                        name.endsWith("@C") -> "Chemistry"
                        else -> "Biology"
                    }
                    name = name.substringBefore('@')
                }
                out.add(Chapter(cls, subject, name, i + 1))
            }
        }
        out
    }

    fun forClass(c: Int): List<Chapter> = all.filter { it.cls == c }
}
