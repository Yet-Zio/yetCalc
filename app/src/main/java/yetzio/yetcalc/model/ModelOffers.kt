package yetzio.yetcalc.model

private const val HUB = "https://huggingface.co/"

/** Models that were tried with this app. All of them have a free licence. */
val MODEL_OFFERS = listOf(
    ModelOffer(
        "Qwen3 0.6B", "Alibaba Cloud (Qwen), Unsloth", "Apache-2.0",
        HUB + "unsloth/Qwen3-0.6B-GGUF/resolve/50968a4468ef4233ed78cd7c3de230dd1d61a56b/Qwen3-0.6B-Q4_K_M.gguf",
        396_705_472, "ac2d97712095a558e31573f62f466a3f9d93990898b0ec79d7c974c1780d524a", 6
    ),
    ModelOffer(
        "Qwen3 0.6B Q8", "Alibaba Cloud (Qwen)", "Apache-2.0",
        HUB + "Qwen/Qwen3-0.6B-GGUF/resolve/23749fefcc72300e3a2ad315e1317431b06b590a/Qwen3-0.6B-Q8_0.gguf",
        639_446_688, "9465e63a22add5354d9bb4b99e90117043c7124007664907259bd16d043bb031", 6
    ),
    ModelOffer(
        "Qwen2.5 0.5B", "Alibaba Cloud (Qwen)", "Apache-2.0",
        HUB + "Qwen/Qwen2.5-0.5B-Instruct-GGUF/resolve/9217f5db79a29953eb74d5343926648285ec7e67/qwen2.5-0.5b-instruct-q4_0.gguf",
        428_730_208, "7671c0c304e6ce5a7fc577bcb12aba01e2c155cc2efd29b2213c95b18edaf6ed", 4
    )
)
