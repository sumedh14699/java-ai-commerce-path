/**
 * The practice ladder for every DSA pattern: 2 easy, 3 medium and 1 hard.
 *
 * Entries hold only a title, difficulty, pattern hint and external link.
 * Never copy problem statements, editorials or paid content. Every link was
 * checked on the `checked` date: the URL resolves to a free problem with this
 * exact title and difficulty.
 *
 * Problem IDs are saved in progress data, so never rename one.
 */
import type { LocalDate } from '../lib/revision.ts';

export type Difficulty = 'easy' | 'medium' | 'hard';

export interface Problem {
  /** Stable ID, "lc-" plus the LeetCode slug. */
  id: string;
  title: string;
  difficulty: Difficulty;
  /** DSA lesson ID this problem practises. */
  pattern: string;
  /** A nudge towards the idea, not the solution. */
  hint: string;
  url: string;
  checked: LocalDate;
}

export const DIFFICULTY_ORDER: readonly Difficulty[] = ['easy', 'medium', 'hard'];
export const LADDER_SHAPE: Readonly<Record<Difficulty, number>> = { easy: 2, medium: 3, hard: 1 };

const CHECKED: LocalDate = '2026-12-24';

function lc(slug: string, title: string, difficulty: Difficulty, pattern: string, hint: string): Problem {
  return {
    id: `lc-${slug}`,
    title,
    difficulty,
    pattern,
    hint,
    url: `https://leetcode.com/problems/${slug}/`,
    checked: CHECKED,
  };
}

export const problems: readonly Problem[] = [
  // Big O and complexity
  lc('running-sum-of-1d-array', 'Running Sum of 1d Array', 'easy', 'dsa-complexity', 'Each answer reuses the one before it. Avoid re-adding from the start.'),
  lc('find-pivot-index', 'Find Pivot Index', 'easy', 'dsa-complexity', 'Know the total first; then the right side is total minus left minus the current value.'),
  lc('product-of-array-except-self', 'Product of Array Except Self', 'medium', 'dsa-complexity', 'Two passes: products to the left, then products to the right. No division needed.'),
  lc('powx-n', 'Pow(x, n)', 'medium', 'dsa-complexity', 'Square the base and halve the exponent: O(log n) instead of O(n). Watch negative n.'),
  lc('count-primes', 'Count Primes', 'medium', 'dsa-complexity', 'Testing each number alone is too slow. Cross out multiples instead.'),
  lc('median-of-two-sorted-arrays', 'Median of Two Sorted Arrays', 'hard', 'dsa-complexity', 'The required time is logarithmic, which rules out merging. Search for a partition.'),

  // Arrays and hashing
  lc('two-sum', 'Two Sum', 'easy', 'dsa-arrays-hashing', 'For each value, ask a map whether its partner has been seen.'),
  lc('contains-duplicate', 'Contains Duplicate', 'easy', 'dsa-arrays-hashing', 'A set answers "seen before?" in constant time on average.'),
  lc('group-anagrams', 'Group Anagrams', 'medium', 'dsa-arrays-hashing', 'Give every anagram the same key, then group by key.'),
  lc('longest-consecutive-sequence', 'Longest Consecutive Sequence', 'medium', 'dsa-arrays-hashing', 'Only start counting at numbers whose predecessor is missing.'),
  lc('subarray-sum-equals-k', 'Subarray Sum Equals K', 'medium', 'dsa-arrays-hashing', 'Count prefix sums in a map. Negative numbers break the sliding window here.'),
  lc('first-missing-positive', 'First Missing Positive', 'hard', 'dsa-arrays-hashing', 'Use the array itself as the hash table: put each value at its own index.'),

  // Two pointers
  lc('valid-palindrome', 'Valid Palindrome', 'easy', 'dsa-two-pointers', 'Walk inwards from both ends, skipping characters that do not count.'),
  lc('merge-sorted-array', 'Merge Sorted Array', 'easy', 'dsa-two-pointers', 'Fill from the back so you never overwrite values you still need.'),
  lc('two-sum-ii-input-array-is-sorted', 'Two Sum II - Input Array Is Sorted', 'medium', 'dsa-two-pointers', 'Sum too small: move the left pointer. Too big: move the right.'),
  lc('3sum', '3Sum', 'medium', 'dsa-two-pointers', 'Sort, fix one number, and run two pointers on the rest. Skip duplicates.'),
  lc('container-with-most-water', 'Container With Most Water', 'medium', 'dsa-two-pointers', 'The shorter wall limits the area, so move that pointer.'),
  lc('trapping-rain-water', 'Trapping Rain Water', 'hard', 'dsa-two-pointers', 'Water at a bar depends on the lower of the tallest walls on each side.'),

  // Sliding window
  lc('maximum-average-subarray-i', 'Maximum Average Subarray I', 'easy', 'dsa-sliding-window', 'Fixed window: add the value entering, subtract the value leaving.'),
  lc('contains-duplicate-ii', 'Contains Duplicate II', 'easy', 'dsa-sliding-window', 'Keep only the last k values in a set as the window slides.'),
  lc('longest-substring-without-repeating-characters', 'Longest Substring Without Repeating Characters', 'medium', 'dsa-sliding-window', 'Grow on the right; when a character repeats, jump left past its last position.'),
  lc('minimum-size-subarray-sum', 'Minimum Size Subarray Sum', 'medium', 'dsa-sliding-window', 'Grow until the sum is big enough, then shrink while it still is.'),
  lc('permutation-in-string', 'Permutation in String', 'medium', 'dsa-sliding-window', 'A fixed window whose character counts must match the pattern\'s counts.'),
  lc('minimum-window-substring', 'Minimum Window Substring', 'hard', 'dsa-sliding-window', 'Track how many required characters are satisfied; shrink only while all are.'),

  // Stack
  lc('valid-parentheses', 'Valid Parentheses', 'easy', 'dsa-stack', 'Push openers; a closer must match the opener on top.'),
  lc('baseball-game', 'Baseball Game', 'easy', 'dsa-stack', 'Each operation only looks at the most recent scores.'),
  lc('min-stack', 'Min Stack', 'medium', 'dsa-stack', 'Store, with each value, the minimum at the time it was pushed.'),
  lc('evaluate-reverse-polish-notation', 'Evaluate Reverse Polish Notation', 'medium', 'dsa-stack', 'Numbers wait on the stack until an operator needs the top two.'),
  lc('daily-temperatures', 'Daily Temperatures', 'medium', 'dsa-stack', 'Keep a stack of days still waiting for a warmer one (a monotonic stack).'),
  lc('basic-calculator', 'Basic Calculator', 'hard', 'dsa-stack', 'On "(", save the running result and sign on the stack; on ")", combine.'),

  // Binary search
  lc('binary-search', 'Binary Search', 'easy', 'dsa-binary-search', 'Decide your loop invariant first, then the update rules follow.'),
  lc('search-insert-position', 'Search Insert Position', 'easy', 'dsa-binary-search', 'Find the first index whose value is at least the target.'),
  lc('find-first-and-last-position-of-element-in-sorted-array', 'Find First and Last Position of Element in Sorted Array', 'medium', 'dsa-binary-search', 'Two lower-bound searches: one for the target, one for target + 1.'),
  lc('koko-eating-bananas', 'Koko Eating Bananas', 'medium', 'dsa-binary-search', 'Search over the answer: a faster speed always works if a slower one does.'),
  lc('time-based-key-value-store', 'Time Based Key-Value Store', 'medium', 'dsa-binary-search', 'Timestamps arrive in order, so each key\'s list is sorted. Find the last one not after t.'),
  lc('split-array-largest-sum', 'Split Array Largest Sum', 'hard', 'dsa-binary-search', 'Guess the largest sum and check greedily whether it is achievable.'),

  // Linked list
  lc('reverse-linked-list', 'Reverse Linked List', 'easy', 'dsa-linked-list', 'Three pointers: previous, current, next. Save next before you rewire.'),
  lc('merge-two-sorted-lists', 'Merge Two Sorted Lists', 'easy', 'dsa-linked-list', 'A dummy head node removes the special case for the first node.'),
  lc('reorder-list', 'Reorder List', 'medium', 'dsa-linked-list', 'Find the middle, reverse the second half, then weave the halves.'),
  lc('remove-nth-node-from-end-of-list', 'Remove Nth Node From End of List', 'medium', 'dsa-linked-list', 'Give one pointer a head start of n nodes, then move both.'),
  lc('lru-cache', 'LRU Cache', 'medium', 'dsa-linked-list', 'A hash map for lookup plus a doubly linked list for recency order.'),
  lc('reverse-nodes-in-k-group', 'Reverse Nodes in k-Group', 'hard', 'dsa-linked-list', 'Check that k nodes remain, reverse that block, then reconnect both ends.'),

  // Trees
  lc('maximum-depth-of-binary-tree', 'Maximum Depth of Binary Tree', 'easy', 'dsa-trees', 'A node\'s depth is one more than its deeper child\'s.'),
  lc('invert-binary-tree', 'Invert Binary Tree', 'easy', 'dsa-trees', 'Swap the children at every node; the order of visiting does not matter.'),
  lc('binary-tree-level-order-traversal', 'Binary Tree Level Order Traversal', 'medium', 'dsa-trees', 'BFS with a queue; the queue size at the start of a level is that level\'s width.'),
  lc('validate-binary-search-tree', 'Validate Binary Search Tree', 'medium', 'dsa-trees', 'Pass down the allowed range; checking only parent and child is not enough.'),
  lc('kth-smallest-element-in-a-bst', 'Kth Smallest Element in a BST', 'medium', 'dsa-trees', 'An in-order walk of a BST visits values in sorted order.'),
  lc('serialize-and-deserialize-binary-tree', 'Serialize and Deserialize Binary Tree', 'hard', 'dsa-trees', 'Write null children explicitly, so the shape can be rebuilt from preorder.'),

  // Tries
  lc('longest-common-prefix', 'Longest Common Prefix', 'easy', 'dsa-tries', 'Compare column by column, or walk a trie until a node branches.'),
  lc('counting-words-with-a-given-prefix', 'Counting Words With a Given Prefix', 'easy', 'dsa-tries', 'Simple with startsWith; with a trie, count words passing through each node.'),
  lc('implement-trie-prefix-tree', 'Implement Trie (Prefix Tree)', 'medium', 'dsa-tries', 'Each node holds its children and a flag for "a word ends here".'),
  lc('design-add-and-search-words-data-structure', 'Design Add and Search Words Data Structure', 'medium', 'dsa-tries', 'A wildcard means trying every child at that level.'),
  lc('search-suggestions-system', 'Search Suggestions System', 'medium', 'dsa-tries', 'Walk the prefix one character at a time and collect up to three sorted words below.'),
  lc('word-search-ii', 'Word Search II', 'hard', 'dsa-tries', 'Put the words in a trie so one grid walk can check all of them at once.'),

  // Heap and top K
  lc('kth-largest-element-in-a-stream', 'Kth Largest Element in a Stream', 'easy', 'dsa-heap', 'Keep a min-heap of size k; its top is the answer.'),
  lc('last-stone-weight', 'Last Stone Weight', 'easy', 'dsa-heap', 'A max-heap always hands you the two heaviest stones.'),
  lc('kth-largest-element-in-an-array', 'Kth Largest Element in an Array', 'medium', 'dsa-heap', 'A size-k min-heap gives O(n log k). Quickselect is another option.'),
  lc('top-k-frequent-elements', 'Top K Frequent Elements', 'medium', 'dsa-heap', 'Count with a map, then keep the k most frequent in a small heap.'),
  lc('k-closest-points-to-origin', 'K Closest Points to Origin', 'medium', 'dsa-heap', 'Compare squared distances; a max-heap of size k evicts the farthest.'),
  lc('find-median-from-data-stream', 'Find Median from Data Stream', 'hard', 'dsa-heap', 'Two heaps: the lower half in a max-heap, the upper half in a min-heap.'),

  // Backtracking
  lc('binary-watch', 'Binary Watch', 'easy', 'dsa-backtracking', 'Choose which LEDs are on; prune hours above 11 and minutes above 59.'),
  lc('sum-of-all-subset-xor-totals', 'Sum of All Subset XOR Totals', 'easy', 'dsa-backtracking', 'For each element, branch on "take it" or "skip it".'),
  lc('subsets', 'Subsets', 'medium', 'dsa-backtracking', 'Take or skip each value and record at the leaves; or loop over the rest and record at every node.'),
  lc('combination-sum', 'Combination Sum', 'medium', 'dsa-backtracking', 'Allow reuse by not advancing the index; stop when the sum passes the target.'),
  lc('permutations', 'Permutations', 'medium', 'dsa-backtracking', 'Mark a value used, recurse, then unmark it: that undo is the backtrack.'),
  lc('n-queens', 'N-Queens', 'hard', 'dsa-backtracking', 'One queen per row; track used columns and both diagonals in sets.'),

  // Graphs
  lc('flood-fill', 'Flood Fill', 'easy', 'dsa-graphs', 'DFS or BFS from the start cell over neighbours of the same colour.'),
  lc('island-perimeter', 'Island Perimeter', 'easy', 'dsa-graphs', 'Each land cell adds four edges, minus one for each land neighbour.'),
  lc('number-of-islands', 'Number of Islands', 'medium', 'dsa-graphs', 'Each new unvisited land cell starts a search that marks its whole island.'),
  lc('course-schedule', 'Course Schedule', 'medium', 'dsa-graphs', 'Topological sort: if some courses never reach in-degree zero, there is a cycle.'),
  lc('rotting-oranges', 'Rotting Oranges', 'medium', 'dsa-graphs', 'Multi-source BFS: start with every rotten orange in the queue at once.'),
  lc('word-ladder', 'Word Ladder', 'hard', 'dsa-graphs', 'BFS over words; neighbours differ by one letter. Generate them, do not compare all pairs.'),

  // Advanced graphs
  lc('find-if-path-exists-in-graph', 'Find if Path Exists in Graph', 'easy', 'dsa-graphs-advanced', 'Solve it with union-find: are source and destination in the same set?'),
  lc('find-the-town-judge', 'Find the Town Judge', 'easy', 'dsa-graphs-advanced', 'Count in-degree and out-degree; the judge has n-1 in and 0 out.'),
  lc('network-delay-time', 'Network Delay Time', 'medium', 'dsa-graphs-advanced', 'Dijkstra from the source; the answer is the largest shortest distance.'),
  lc('redundant-connection', 'Redundant Connection', 'medium', 'dsa-graphs-advanced', 'Union edges one by one; the first edge joining an already-connected pair is the extra one.'),
  lc('min-cost-to-connect-all-points', 'Min Cost to Connect All Points', 'medium', 'dsa-graphs-advanced', 'A minimum spanning tree: Prim\'s on the dense graph, or Kruskal\'s with union-find.'),
  lc('swim-in-rising-water', 'Swim in Rising Water', 'hard', 'dsa-graphs-advanced', 'Dijkstra where a path costs its highest cell, not the sum.'),

  // 1D DP
  lc('climbing-stairs', 'Climbing Stairs', 'easy', 'dsa-dp-1d', 'The ways to reach a step come from the two steps below it.'),
  lc('min-cost-climbing-stairs', 'Min Cost Climbing Stairs', 'easy', 'dsa-dp-1d', 'The cheapest way to a step is via the cheaper of the two before it.'),
  lc('house-robber', 'House Robber', 'medium', 'dsa-dp-1d', 'At each house: rob it plus the best from two back, or skip it.'),
  lc('coin-change', 'Coin Change', 'medium', 'dsa-dp-1d', 'Fewest coins for each amount from 0 up, trying every coin as the last one.'),
  lc('longest-increasing-subsequence', 'Longest Increasing Subsequence', 'medium', 'dsa-dp-1d', 'O(n²) DP first: the longest one ending at each index. Then try binary search.'),
  lc('longest-valid-parentheses', 'Longest Valid Parentheses', 'hard', 'dsa-dp-1d', 'dp[i] is the longest valid run ending at i; a ")" can extend an earlier run.'),

  // 2D DP and knapsack
  lc('pascals-triangle', "Pascal's Triangle", 'easy', 'dsa-dp-2d', 'Each inner value is the sum of the two above it.'),
  lc('is-subsequence', 'Is Subsequence', 'easy', 'dsa-dp-2d', 'Two pointers solve it; think about how a 2D table would extend to many queries.'),
  lc('unique-paths', 'Unique Paths', 'medium', 'dsa-dp-2d', 'Paths into a cell come from the cell above and the cell to the left.'),
  lc('longest-common-subsequence', 'Longest Common Subsequence', 'medium', 'dsa-dp-2d', 'Characters match: diagonal plus one. Otherwise: the better of up and left.'),
  lc('partition-equal-subset-sum', 'Partition Equal Subset Sum', 'medium', 'dsa-dp-2d', 'A 0/1 knapsack: can some items reach exactly half the total?'),
  lc('distinct-subsequences', 'Distinct Subsequences', 'hard', 'dsa-dp-2d', 'Count, do not just check: when characters match, use it or skip it.'),

  // Greedy
  lc('assign-cookies', 'Assign Cookies', 'easy', 'dsa-greedy', 'Sort both lists; give each child the smallest cookie that satisfies them.'),
  lc('lemonade-change', 'Lemonade Change', 'easy', 'dsa-greedy', 'When giving change, use larger notes first.'),
  lc('jump-game', 'Jump Game', 'medium', 'dsa-greedy', 'Track the farthest index you can reach so far.'),
  lc('gas-station', 'Gas Station', 'medium', 'dsa-greedy', 'If the tank goes negative, no station up to here can be the start.'),
  lc('partition-labels', 'Partition Labels', 'medium', 'dsa-greedy', 'A part must stretch to the last position of every letter inside it.'),
  lc('candy', 'Candy', 'hard', 'dsa-greedy', 'One pass left to right, one pass right to left; take the larger need.'),

  // Intervals
  lc('summary-ranges', 'Summary Ranges', 'easy', 'dsa-intervals', 'Extend the current range while the next number is one more.'),
  lc('teemo-attacking', 'Teemo Attacking', 'easy', 'dsa-intervals', 'Each new interval adds only the part that does not overlap the previous one.'),
  lc('merge-intervals', 'Merge Intervals', 'medium', 'dsa-intervals', 'Sort by start; merge while the next start is within the current end.'),
  lc('insert-interval', 'Insert Interval', 'medium', 'dsa-intervals', 'Three phases: before the new interval, overlapping it, after it.'),
  lc('non-overlapping-intervals', 'Non-overlapping Intervals', 'medium', 'dsa-intervals', 'Keep the interval that ends earliest; it leaves the most room.'),
  lc('data-stream-as-disjoint-intervals', 'Data Stream as Disjoint Intervals', 'hard', 'dsa-intervals', 'Keep intervals in a sorted map and merge with neighbours on insert.'),

  // Bits and maths
  lc('single-number', 'Single Number', 'easy', 'dsa-bits-math', 'x ^ x is 0 and x ^ 0 is x.'),
  lc('number-of-1-bits', 'Number of 1 Bits', 'easy', 'dsa-bits-math', 'n & (n - 1) clears the lowest set bit.'),
  lc('sum-of-two-integers', 'Sum of Two Integers', 'medium', 'dsa-bits-math', 'XOR adds without carry; AND shifted left is the carry.'),
  lc('reverse-integer', 'Reverse Integer', 'medium', 'dsa-bits-math', 'Check for overflow before you multiply by 10, not after.'),
  lc('bitwise-and-of-numbers-range', 'Bitwise AND of Numbers Range', 'medium', 'dsa-bits-math', 'Only the common binary prefix of both ends survives.'),
  lc('max-points-on-a-line', 'Max Points on a Line', 'hard', 'dsa-bits-math', 'Count slopes from each point; reduce them with gcd to avoid floating point.'),
];

export function problemsForPattern(pattern: string): Problem[] {
  return problems
    .filter((p) => p.pattern === pattern)
    .sort((a, b) => DIFFICULTY_ORDER.indexOf(a.difficulty) - DIFFICULTY_ORDER.indexOf(b.difficulty));
}

const byId = new Map(problems.map((p) => [p.id, p]));

export function getProblem(id: string): Problem | undefined {
  return byId.get(id);
}
