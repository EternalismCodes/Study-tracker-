package com.eternal.studystreak

data class Chapter(val cls: Int, val subject: String, val name: String, val no: Int)

/**
 * NCERT chapter list for classes 6 to 12 (Maths, Science, and Physics / Chemistry / Biology from class 11).
 * Science up to class 10 is one book; each chapter is tagged P, C or B so it can count towards a subject.
 * Chapter names follow the long-standing editions; newer editions can differ a little.
 */
object Ncert {
    private val raw = """
6|Maths|Knowing Our Numbers;Whole Numbers;Playing with Numbers;Basic Geometrical Ideas;Understanding Elementary Shapes;Integers;Fractions;Decimals;Data Handling;Mensuration;Algebra;Ratio and Proportion;Symmetry;Practical Geometry
6|Science|Food: Where Does It Come From@B;Components of Food@B;Fibre to Fabric@C;Sorting Materials into Groups@C;Separation of Substances@C;Changes Around Us@C;Getting to Know Plants@B;Body Movements@B;The Living Organisms and Their Surroundings@B;Motion and Measurement of Distances@P;Light, Shadows and Reflections@P;Electricity and Circuits@P;Fun with Magnets@P;Water@C;Air Around Us@C;Garbage In, Garbage Out@C
7|Maths|Integers;Fractions and Decimals;Data Handling;Simple Equations;Lines and Angles;The Triangle and Its Properties;Congruence of Triangles;Comparing Quantities;Rational Numbers;Practical Geometry;Perimeter and Area;Algebraic Expressions;Exponents and Powers;Symmetry;Visualising Solid Shapes
7|Science|Nutrition in Plants@B;Nutrition in Animals@B;Fibre to Fabric@C;Heat@P;Acids, Bases and Salts@C;Physical and Chemical Changes@C;Weather, Climate and Adaptations of Animals to Climate@B;Winds, Storms and Cyclones@P;Soil@B;Respiration in Organisms@B;Transportation in Animals and Plants@B;Reproduction in Plants@B;Motion and Time@P;Electric Current and Its Effects@P;Light@P;Water: A Precious Resource@C;Forests: Our Lifeline@B;Wastewater Story@C
8|Maths|Rational Numbers;Linear Equations in One Variable;Understanding Quadrilaterals;Practical Geometry;Data Handling;Squares and Square Roots;Cubes and Cube Roots;Comparing Quantities;Algebraic Expressions and Identities;Visualising Solid Shapes;Mensuration;Exponents and Powers;Direct and Inverse Proportions;Factorisation;Introduction to Graphs;Playing with Numbers
8|Science|Crop Production and Management@B;Microorganisms: Friend and Foe@B;Synthetic Fibres and Plastics@C;Materials: Metals and Non-Metals@C;Coal and Petroleum@C;Combustion and Flame@C;Conservation of Plants and Animals@B;Cell: Structure and Functions@B;Reproduction in Animals@B;Reaching the Age of Adolescence@B;Force and Pressure@P;Friction@P;Sound@P;Chemical Effects of Electric Current@P;Some Natural Phenomena@P;Light@P;Stars and the Solar System@P;Pollution of Air and Water@C
9|Maths|Number Systems;Polynomials;Coordinate Geometry;Linear Equations in Two Variables;Introduction to Euclid's Geometry;Lines and Angles;Triangles;Quadrilaterals;Areas of Parallelograms and Triangles;Circles;Constructions;Heron's Formula;Surface Areas and Volumes;Statistics;Probability
9|Science|Matter in Our Surroundings@C;Is Matter Around Us Pure@C;Atoms and Molecules@C;Structure of the Atom@C;The Fundamental Unit of Life@B;Tissues@B;Diversity in Living Organisms@B;Motion@P;Force and Laws of Motion@P;Gravitation@P;Work and Energy@P;Sound@P;Why Do We Fall Ill@B;Natural Resources@B;Improvement in Food Resources@B
10|Maths|Real Numbers;Polynomials;Pair of Linear Equations in Two Variables;Quadratic Equations;Arithmetic Progressions;Triangles;Coordinate Geometry;Introduction to Trigonometry;Some Applications of Trigonometry;Circles;Constructions;Areas Related to Circles;Surface Areas and Volumes;Statistics;Probability
10|Science|Chemical Reactions and Equations@C;Acids, Bases and Salts@C;Metals and Non-metals@C;Carbon and Its Compounds@C;Periodic Classification of Elements@C;Life Processes@B;Control and Coordination@B;How Do Organisms Reproduce@B;Heredity and Evolution@B;Light: Reflection and Refraction@P;The Human Eye and the Colourful World@P;Electricity@P;Magnetic Effects of Electric Current@P;Sources of Energy@P;Our Environment@B;Management of Natural Resources@B
11|Maths|Sets;Relations and Functions;Trigonometric Functions;Principle of Mathematical Induction;Complex Numbers and Quadratic Equations;Linear Inequalities;Permutations and Combinations;Binomial Theorem;Sequences and Series;Straight Lines;Conic Sections;Introduction to Three Dimensional Geometry;Limits and Derivatives;Statistics;Probability
11|Physics|Units and Measurements;Motion in a Straight Line;Motion in a Plane;Laws of Motion;Work, Energy and Power;System of Particles and Rotational Motion;Gravitation;Mechanical Properties of Solids;Mechanical Properties of Fluids;Thermal Properties of Matter;Thermodynamics;Kinetic Theory;Oscillations;Waves
11|Chemistry|Some Basic Concepts of Chemistry;Structure of Atom;Classification of Elements and Periodicity in Properties;Chemical Bonding and Molecular Structure;States of Matter;Thermodynamics;Equilibrium;Redox Reactions;Hydrogen;The s-Block Elements;Some p-Block Elements;Organic Chemistry: Some Basic Principles and Techniques;Hydrocarbons;Environmental Chemistry
11|Biology|The Living World;Biological Classification;Plant Kingdom;Animal Kingdom;Morphology of Flowering Plants;Anatomy of Flowering Plants;Structural Organisation in Animals;Cell: The Unit of Life;Biomolecules;Cell Cycle and Cell Division;Transport in Plants;Mineral Nutrition;Photosynthesis in Higher Plants;Respiration in Plants;Plant Growth and Development;Breathing and Exchange of Gases;Body Fluids and Circulation;Excretory Products and Their Elimination;Locomotion and Movement;Neural Control and Coordination;Chemical Coordination and Integration
12|Maths|Relations and Functions;Inverse Trigonometric Functions;Matrices;Determinants;Continuity and Differentiability;Application of Derivatives;Integrals;Application of Integrals;Differential Equations;Vector Algebra;Three Dimensional Geometry;Linear Programming;Probability
12|Physics|Electric Charges and Fields;Electrostatic Potential and Capacitance;Current Electricity;Moving Charges and Magnetism;Magnetism and Matter;Electromagnetic Induction;Alternating Current;Electromagnetic Waves;Ray Optics and Optical Instruments;Wave Optics;Dual Nature of Radiation and Matter;Atoms;Nuclei;Semiconductor Electronics
12|Chemistry|The Solid State;Solutions;Electrochemistry;Chemical Kinetics;Surface Chemistry;The p-Block Elements;The d and f Block Elements;Coordination Compounds;Haloalkanes and Haloarenes;Alcohols, Phenols and Ethers;Aldehydes, Ketones and Carboxylic Acids;Amines;Biomolecules;Polymers;Chemistry in Everyday Life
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
