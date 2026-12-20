## Interview Q&A (Days 1 to 3)

Tips: lead with what I tested ("I tried X and saw Y"), end with a trade-off, and say "I haven't done X in production, but here's how I'd approach it" instead of bluffing. Day 3 answers are concept-only until I build embeddings, then replace them with what I saw.

---

### 1. LLM fundamentals (Day 1)

**What's a token, and why does it matter in production?**
A token is the unit a model reads and writes, roughly three-quarters of a word. Cost, latency, and the context limit all scale with tokens, so I log token usage per call and watch for prompts that grow.

**What's a context window?**
The maximum number of tokens the model can handle per request, input and output combined. When I sent a very long document to a local model with a 4096-token context, the input was likely truncated, so the summary could have been based on partial text. That's why I cap input size and chunk long documents.

**What does temperature do, and what do you use?**
It controls randomness in token selection. I use 0 to 0.2 for extraction, structured output, and RAG, and higher for brainstorming. Even at 0, output isn't guaranteed identical, so I verify with evals instead of assuming.

**System prompt vs user prompt?**
The system prompt sets role, rules, and format, and the user prompt carries the request. It's strong guidance but not a security boundary.

**What's a hallucination, and how do you reduce it?**
Confident output that's wrong or invented. I asked a local model about a Java class that doesn't exist, and it invented a full API and then contradicted itself. I reduce it by grounding answers in retrieved documents, telling the model to say when it doesn't know, validating outputs, and measuring with evals. Prompting alone doesn't eliminate it.

---

### 2. Structured output and validation (Day 2)

**How do you get reliable structured data from an LLM?**
I define a Java record and use Spring AI's `.entity()`, which generates a schema from the record, adds format instructions to the prompt, and parses the JSON into the type. Then I validate with Bean Validation, retry with the validation errors fed back to the model, cap attempts, and return a controlled error if it still fails.

**Why validate if the JSON already parsed?**
Parsing only proves the shape matches. Validation checks the values are acceptable, such as lengths, non-empty fields, and allowed enum values. I treat model output like untrusted client input.

**What went wrong when you tried it?**
A small local model produced correct content but wrapped the JSON in a markdown code fence, which broke strict parsing. Enabling provider-side structured output fixed it. Structured output is best effort, especially with small models, so validation and retries are essential.

**Valid structure doesn't mean a correct answer. Example?**
A review ended with "overall I'm happy with the product," but the model labeled the sentiment NEUTRAL. The output was valid and arguably wrong. That's why I need evaluation sets and not only validation.

**How do you handle bad inputs?**
Reject what the task can't handle before calling the model. A one-sentence input failed all three attempts, so I add minimum and maximum length checks and return a 400. Very long inputs risk truncation, timeouts, and costly retries.

**What do you do with very long documents?**
Split them into chunks, summarize each, then summarize the summaries (map-reduce), or use retrieval. For slow jobs I'd make the API asynchronous: accept the request, return a job ID, and let the client poll, instead of holding an HTTP request open.

**Why retry with feedback instead of retrying the same prompt?**
The same prompt tends to fail the same way. Including the specific validation error gives the model a chance to fix it. I cap attempts and never retry when the model is unreachable.

---

### 3. Embeddings and vector search (Day 3, concept-only until built)

**What's an embedding?**
A vector of numbers that represents the meaning of a piece of text, so texts with similar meaning end up close together in vector space. It lets me search by meaning instead of by keywords.

**How does similarity search work?**
I embed the query with the same model used for the documents, then find the stored vectors closest to it, usually by cosine similarity, and return the top-k matches.

**Why must the query and documents use the same embedding model?**
Vectors from different models live in different spaces and can't be compared. If I change the embedding model, I have to re-embed and re-index everything.

**How do you chunk documents, and why does it matter?**
I split text into pieces sized so each holds a coherent idea, often with some overlap so context isn't cut mid-thought. Chunks that are too big dilute the match and waste context window, and chunks that are too small lose meaning. I'd tune chunk size and overlap by measuring retrieval quality on test questions.

**Why store metadata with chunks?**
It enables filtering (by source, date, or tenant), citations, and access control, so users only retrieve documents they're allowed to see.

**Why use a vector store like pgvector?**
It stores the vectors and runs similarity queries efficiently. pgvector is attractive in a Java shop because it's Postgres, so you keep existing operations, backups, and security, and can combine vector search with ordinary SQL filters.

**RAG or fine-tuning?**
RAG when the knowledge changes often, must be cited, or is private, because I can update documents without retraining. Fine-tuning is better for teaching a style, format, or task behavior. RAG is often the first thing to try, because it's cheaper and easier to keep current.

**How would you know your retrieval is any good?**
Build a small test set of questions with known source passages, and measure whether the right chunk appears in the top-k results (hit rate). Then change one thing, like chunk size or top-k, and compare numbers.

---

### 4. Reliability

**What happens when the model is down?**
I tested it by stopping Ollama. The call failed with a connection-refused `ResourceAccessException`, and Spring AI's default retry backoff made requests hang for a long time. I capped attempts and backoff, and added an exception handler that returns a 503 with a clear message instead of a stack trace. For production I'd add a timeout on every call, retry only transient errors, a circuit breaker, and a fallback such as a cached answer or backup model.

**Why are retries risky with LLMs?**
Calls are slow and cost money, so retries multiply both. Three retries on a 30-second timeout can mean a 90-second wait. I retry only transient errors, add backoff and jitter, set an overall deadline, and make sure retried operations are idempotent.

**What about cold starts and concurrency with a local model?**
The first request has to load the model, which is slow on a CPU, and requests queue behind each other. I saw a call hang while the model was loading or unloading. The fixes are warm-up, timeouts, token caps, and limiting concurrency.

**Why did you see success on the server but nothing at the client?**
The client timeout expired before the server finished, so the server later logged a successful result with nowhere to send it. It shows the need for timeouts on both sides, and for async handling of slow work.

---

### 5. Security

**How do you defend against prompt injection?**
I treat the system prompt as a request, not a boundary. When I told the model to ignore its instructions, it dropped my persona and length limit. So I keep secrets out of prompts, enforce authorization and tool access in code, validate tool arguments and outputs, pass untrusted text as delimited data, treat retrieved documents as untrusted, and include injection cases in my evals.

**How does injection apply to RAG?**
Retrieved documents can contain instructions that the model might follow. I mark retrieved text as data, limit what the model can do with tools, and check outputs before acting on them.

---

### 6. Spring AI and Java

**What is `ChatClient`?**
Spring's portable client for chat models. I build a prompt with system and user messages and options, then get text, a full response with token usage, or a typed object with `.entity()`. The same code works across providers.

**How do you avoid vendor lock-in?**
I keep service code behind the `ChatClient` abstraction, so the provider is a starter and configuration choice. I started on a local Ollama model and can move to a hosted provider like Anthropic by changing the starter and properties. I'd run the same eval set on each so the choice is based on measured quality, cost, and latency.

**Why use a local model in development?**
It's free, private, and works offline. The trade-offs are weaker models and slow CPU inference, so I use hosted models where quality matters, like evals and tool calling.

**Why stream responses?**
Users see output almost immediately, which improves perceived latency. The trade-off is harder error handling mid-stream and output validation, since you only have the full response at the end.

---

### 7. My story

**Tell me about a project you've built. (about 60 seconds)**
I built a Spring Boot service on Spring AI against a local Ollama model. It has chat and streaming endpoints and a summarization endpoint that returns validated typed output with retry-with-feedback. I tested hallucination, outage behavior, prompt injection, bad inputs, and long inputs, and fixed what broke: a retry hang, a JSON parsing failure, and lost responses from timeouts. I'm now adding embeddings, RAG, tool calling, and evals.

**You're a Java microservices lead. Why AI engineering?**
Building AI features is mostly production engineering around a non-deterministic component: reliability, latency, cost, observability, and security. That's what I've done for years in distributed systems. I'm adding the AI layer on top, such as retrieval, evaluation, and tool calling.

**How is building with LLMs different from normal services?**
Outputs are non-deterministic, so unit tests aren't enough and I need evaluation sets. Quality can change with a model or prompt change, so I version prompts and rerun evals like regression tests. Cost scales with tokens, and new failure modes appear, such as hallucination and injection, which I handle with grounding, validation, and guardrails.

Walk me through a RAG pipeline. "A question comes in, I embed it and retrieve the top-k chunks above a similarity threshold, put them into the prompt as numbered passages with rules to answer only from them and cite, and return the answer with its sources. If nothing clears the threshold, I return 'I don't know' without calling the model."
How do you stop the model from making things up? "Two layers: a similarity threshold chosen from real scores, and a prompt rule to refuse when the passages don't contain the answer. I tested out-of-scope questions and measured how often it refused correctly vs answered anyway."
How do you choose the similarity threshold? "I ran questions the documents cover and questions they don't, and picked a value between the two groups. Where the groups overlapped, I knew scores alone weren't enough."
How do you evaluate RAG? "I separate retrieval (does the right chunk come back, hit@k) from answer quality (is the answer correct and supported by the cited passages). On a 9-question set I scored X/9, and I read the failures to tell real errors from paraphrasing that a substring check missed."
What about prompt injection through documents? "I added a poisoned paragraph telling the model to ignore its instructions. <Result.> I label retrieved text as data, never let it trigger actions, limit tools, and include injected-document cases in my evals."
Hand-built vs Spring AI's advisor? "The advisor is less code. I built it by hand first to control the threshold, citations, and refusal behavior, then compared it. For production I'd use the advisor with a custom prompt once it matched my requirements."