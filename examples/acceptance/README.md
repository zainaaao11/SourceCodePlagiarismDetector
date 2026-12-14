# Labeled acceptance dataset

The dataset contains 30 generated Java submissions. Two pairs deliberately change
identifiers, comments, and formatting while preserving the normalized token
sequence. The other 26 submissions are distractors. These fixtures are for a
known-pair acceptance test.

Use k = 5, w = 4, and a 0% result threshold. Both pairs listed in
`expected-pairs.tsv` must appear within the first five ranked results. Each must
have at least one verified source range on both sides. A missing pair fails the
test. The 30 distinct students produce 435 eligible pairs. The check runs with
`mvn verify` and can be run alone with `mvn -Dtest=DetectionQualityTest test`.
