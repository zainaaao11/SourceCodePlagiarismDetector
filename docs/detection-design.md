# Detection Design

**Project:** Source Code Plagiarism Detector

## 1. Overview

The detection engine identifies similarities between student submissions through tokenization, normalization, k-gram generation, Rabin–Karp rolling hashing, and winnowing.

The engine operates independently of JavaFX and MySQL.

## 2. Detection Pipeline

The detection process follows these stages:

1. **Tokenizer:** Convert source code into a sequence of tokens.
2. **Normalizer:** Replace identifiers and literals with placeholders after the lexers discard comments.
3. **k-gram generation:** Generate overlapping sequences of `k` normalized tokens.
4. **Rabin–Karp rolling hash:** Calculate a hash for each k-gram.
5. **Winnowing:** Select representative fingerprints.
6. **Similarity calculation:** Compare fingerprints between submissions.

Java and Python use separate tokenizers and are compared only against submissions written in the same language.

## 3. Tokenizer and Normalizer

The tokenizer identifies meaningful source-code elements, including keywords, identifiers, operators, literals, and punctuation.

The lexer discards comments. The normalizer:

- Replaces identifiers with `ID`.
- Replaces literals with standardized placeholders.
- Preserves keywords, operators, and relevant structural tokens.

Each token retains enough positional information to locate its corresponding source-code region. Each normalized token stores its original start offset (inclusive) and end offset (exclusive), measured in Java String UTF-16 code units. The original source text is preserved unchanged. Python structural tokens include meaningful newlines and indentation/dedentation; formatting changes must preserve program structure.

## 4. k-gram Generation

Given a sequence of `n` normalized tokens, a k-gram is a sequence of `k` consecutive tokens.

The number of k-grams is:

\[
n-k+1
\]

for \(n \geq k\).

The value of `k` is configurable. It must be a positive integer. Files with fewer than `k` normalized tokens produce no fingerprints.

## 5. Rabin–Karp Rolling Hash

Each k-gram is converted into a numerical hash using a polynomial rolling hash.

For token values \(t_0,\ldots,t_{k-1}\):

\[
H=\left(\sum_{i=0}^{k-1}t_i b^{k-1-i}\right)\bmod p
\]

Where:

- \(b\) is the hash base.
- \(p\) is the modulus.
- \(t_i\) is the deterministic numerical representation of a token.

The next hash is calculated from the previous hash by removing the outgoing token and adding the incoming token.

This allows the k-gram hashes to be calculated efficiently in a linear pass through the token sequence.

## 6. Winnowing

Winnowing selects representative fingerprints from the sequence of k-gram hashes.

For every window containing `w` consecutive hashes:

- Select the minimum hash.
- In case of ties, select the rightmost minimum.
- Avoid storing the same selected fingerprint position repeatedly.

Each fingerprint contains its hash and position.

The algorithm guarantees that an identical normalized token sequence of at least:

\[
t=k+w-1
\]

consecutive tokens contains a shared selected fingerprint, assuming consistent hashing and windowing.

Both `k` and `w` are configurable. Both must be positive integers. If fewer than `w` hashes are available, the file produces no fingerprints because there is no complete window. The shared-fingerprint guarantee above does not guarantee a high overall similarity score.

## 7. Multi-file Submissions

Each source file is tokenized and fingerprinted independently.

The fingerprints of all source files belonging to one submission are combined into a submission-level fingerprint set.

Fingerprints retain their source-file references and positions so matching code can be located later.

This allows complete student projects to be compared without concatenating their source files into a single token stream.

## 8. Similarity Calculation

The initial similarity measure is **Jaccard similarity**, calculated using the sets of distinct fingerprint hashes.

For two submissions \(A\) and \(B\):

\[
Similarity(A,B)=
\frac{|F_A\cap F_B|}{|F_A\cup F_B|}\times100
\]

Where:

- \(F_A\) is the fingerprint-hash set of submission A.
- \(F_B\) is the fingerprint-hash set of submission B.

If both sets are empty, the similarity is defined as 0%.

Jaccard similarity provides a symmetric percentage between 0% and 100%. It is a fingerprint-set similarity estimate, not the percentage of copied source lines or proof of plagiarism.

The scorer intersects in-memory sets of distinct hashes for eligible same-language submissions. When the teacher opens two source files, an indexed SQL join retrieves shared fingerprint positions for that run and those files. These positions seed the verified highlights. Pairs with no shared hashes have a score of 0%.

The final ranked list displays suspicious pairs in descending order of similarity.

## 9. Matching Code Blocks

Matching fingerprints serve as starting points for locating similar source-code regions.

The application uses the associated source-file references and token positions to identify and verify matching normalized token sequences. Starting from a shared fingerprint, compare the actual `k` normalized tokens. Discard unequal sequences even if their hashes match. Extend verified matches in both directions while tokens remain equal, staying within each file. Merge overlapping matches only when both file ranges have the same token alignment, and map the final ranges to the original source offsets. Reconstruct these ranges when opening a saved comparison using its run configuration.

These matches are mapped back to the original source code and highlighted in the side-by-side code view.

Matching hash values alone are not treated as proof that two original token sequences are identical.

## 10. Configurable Parameters

The teacher can configure:

- `k`: k-gram length.
- `w`: Winnowing window size.
- Similarity threshold.

Each analysis creates an `AnalysisRun` recording `k`, `w`, algorithm version, assignment, creation time, and status. Generate fingerprints for all included submissions, including historical ones, under that run. Changing `k` or `w` starts a new run and does not overwrite previous fingerprints or results. Fixed hash settings and deterministic token-value mapping are part of the algorithm version.

Changing only the similarity threshold filters existing comparison results without repeating the detection process.

## 11. Detection Testing

The detection engine is tested using JUnit 5.

Tests cover:

- Normalization of renamed identifiers and modified comments.
- Rolling hashes and winnowing against hand-computed examples.
- Similarity between identical submissions.
- Similarity after identifier renaming.
- Similarity after method reordering.
- Similarity between unrelated programs.

The detection-quality test uses a labelled dataset containing known copied pairs.

The test fails if a required copied pair is missed.