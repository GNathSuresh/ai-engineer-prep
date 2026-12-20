## Interview Q&A (Days 1 to 3)

Tips: lead with what I tested ("I tried X and saw Y"), end with a trade-off, and say "I haven't done X in production, but here's how I'd approach it" instead of bluffing. Fill in every `<...>` placeholder with my real numbers before the interview.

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
I define a Java record for the shape I want and finish the Spring AI call with `.entity()` instead of `.content()`. Three things happen: Spring AI generates a JSON schema from the record, appends format instructions with that schema to the prompt, and then parses the model's JSON into my record. That gives me a typed object instead of text I'd have to parse by hand.

It's only best effort, though, because the model is just asked to follow the format. In my project, a small local model returned correct content wrapped in a markdown code fence, which broke parsing. Turning on provider-side structured output, which constrains the model's output to the schema, fixed that.

Even then, valid JSON isn't necessarily a valid answer. So I validate the parsed object with Bean Validation, retry with the validation errors fed back to the model, cap the attempts, and return a controlled error if it still fails. I treat model output like untrusted client input.

*Short version (15 seconds):* "I define a record, and `.entity()` turns it into a JSON schema, adds it to the prompt as format instructions, and parses the model's JSON back into the record. It's best effort, so I add provider-side enforcement where supported, plus Bean Validation and retries."

**Why validate if the JSON already parsed?**
Parsing only proves the shape matches. Validation checks the values are acceptable, such as lengths, non-empty fields, and allowed enum values. I treat model output like untrusted client input.

**What went wrong when you tried it?**
A small local model produced correct content but wrapped the JSON in a markdown code fence, which broke strict parsing. Enabling provider-side structured output fixed it. Structured output is best effort, especially with small models, so validation and retries are essential.

**Valid structure doesn't mean a correct answer. Example?**
A review ended with "overall I'm happy with the product," but the model labeled the sentiment NEUTRAL. The output was valid and arguably wrong. That's why I need evaluation sets and not only validation.

**How do you handle bad inputs?**
Reject what the task can't handle before calling the model. A one-sentence input failed all three attempts, so I added minimum and maximum length checks that return a 400. Very long inputs risk truncation, timeouts, and costly retries.

**What do you do with very long documents?**
I hit this problem with a 1000-line input: it exceeded the model's context window and the client timed out, so the server logged a success that nobody received. I haven't built the fix yet, but I'd split the text into chunks, summarize each, then summarize the summaries (map-reduce), or use retrieval, which I'm building now. For slow jobs I'd make the API asynchronous: return a job ID and let the client poll, instead of holding an HTTP request open. <Update this answer if I build the map-reduce or async POC.>

**Why retry with feedback instead of retrying the same prompt?**
My validation loop feeds the specific errors back into the prompt, and I saw a request succeed on attempt 2 after a failed first attempt. At temperature 0 the same prompt tends to fail the same way, so feedback gives the model something to change. I cap attempts and never retry when the model is unreachable. <If I run the feedback vs plain-retry POC, add: feedback succeeded N/10 vs plain retry M/10.>

---

### 3. Embeddings, vector search, and chunking (Day 3)

**What's an embedding?**
A vector of numbers that represents the meaning of a piece of text, so texts with similar meaning end up close together. I used a local model (`nomic-embed-text` through Ollama) that produced vectors with <N> dimensions. It lets me search by meaning instead of by keywords.

**How did you see that embeddings capture meaning?**
I wrote a small endpoint that embeds two sentences and computes cosine similarity by hand. "How do I reset my password" against "I forgot my login credentials" scored <x>, while against "The cat sat on the mat" it scored <y>, even though the first pair shares almost no words.

**How does similarity search work?**
I embed the query with the same model used for the documents, then find the stored vectors closest to it, usually by cosine similarity, and return the top-k matches with their scores.

**Why must the query and documents use the same embedding model?**
Vectors from different models live in different spaces and can't be compared, and scores aren't comparable across models either. If I change the embedding model, I have to re-embed and re-index everything.

**Does vector search tell you when nothing relevant exists?**
No. When I searched my small policy knowledge base for "What is the capital of France," it still returned the nearest chunks, with scores of <x>. Vector search always returns something, so a RAG system needs a similarity threshold and an explicit "I don't know" path, and the threshold has to be tuned on real queries.

**How did you chunk documents, and what did you learn?**
I made the chunking strategy configurable (paragraph, line, or sentence) and compared them on the same questions. My first retrieval test scored 12 out of 12 for both strategies, which told me the test was too easy: only 10 chunks, and the questions reused the document's own wording. I rebuilt it with confusable documents (for example, contractor vs employee policies) and paraphrased questions, and got paragraph hit@1 <X>/12 vs sentence <Y>/12. <Describe what I saw.> A test that everything passes doesn't tell you anything.

**What are the trade-offs between small and large chunks?**
Small chunks are more precise but can lose context (a sentence about "carrying over unused days" doesn't say it's about vacation). Large chunks keep context but dilute the match when they mix topics, and they use more of the context window. I'd tune size and overlap by measuring retrieval quality, and could prepend a section title to each chunk.

**How do you evaluate retrieval?**
I built a small question set with a known expected passage for each question and measured hit@1 and hit@3 (whether the right chunk is first, or in the top three). Two cautions: checking that a chunk *contains* a phrase slightly favors larger chunks, and retrieval accuracy isn't answer accuracy, so I also check the final generated answers.

**Why store metadata with chunks?**
It enables filtering (by source, date, or tenant), citations, and access control, so users only retrieve documents they're allowed to see. I stored the source file, chunk index, and chunking strategy.

**Why did you use an in-memory vector store, and what would you use in production?**
Spring AI's `SimpleVectorStore` is in memory and good for learning: it's rebuilt at startup and doesn't survive restarts. It uses the same `VectorStore` interface as production stores, so the code carries over. In production I'd use something like pgvector, which is attractive in a Java shop because it's Postgres, so I keep existing operations, backups, and security and can combine vector search with SQL filters.

**RAG or fine-tuning?**
RAG when the knowledge changes often, must be cited, or is private, because I can update documents without retraining. Fine-tuning is better for teaching a style, format, or task behavior. RAG is often the first thing to try, because it's cheaper and easier to keep current.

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
I built a Spring Boot service on Spring AI against a local Ollama model. It has chat and streaming endpoints, a summarization endpoint that returns validated typed output with retry-with-feedback, and a semantic search over a small knowledge base using local embeddings. I tested hallucination, outage behavior, prompt injection, bad inputs, long inputs, and chunking strategies, and fixed what broke: a retry hang, a JSON parsing failure, lost responses from timeouts, and a retrieval test that was too easy to tell anything apart. I'm now building the RAG pipeline on top of it, with evals and tool calling next.

**You're a Java microservices lead. Why AI engineering?**
Building AI features is mostly production engineering around a non-deterministic component: reliability, latency, cost, observability, and security. That's what I've done for years in distributed systems. I'm adding the AI layer on top, such as retrieval, evaluation, and tool calling.

**How is building with LLMs different from normal services?**
Outputs are non-deterministic, so unit tests aren't enough and I need evaluation sets. Quality can change with a model or prompt change, so I version prompts and rerun evals like regression tests. Cost scales with tokens, and new failure modes appear, such as hallucination and injection, which I handle with grounding, validation, and guardrails.