# app.py
from fastapi import FastAPI, HTTPException
from pydantic import BaseModel
import uvicorn
from textrank_algorithm import ImprovedTextRank

app = FastAPI(title="NLP Summary Algorithm API")


# 根路由
@app.get("/")
async def root():
    return {"message": "算法微服务运行正常！请通过 POST /api/summarize 调用我。"}


# 1. 定义请求体结构
class SummaryRequest(BaseModel):
    text: str
    sentence_count: int = 3
    similarity_threshold: float = 0.10
    damping_factor: float = 0.85
    title_weight: float = 1.5
    first_para_weight: float = 1.3
    last_para_weight: float = 1.1
    # 可以支持从 Spring Boot 传递自定义停用词表过来
    custom_stopwords: list[str] | None = None

# 2. 提供对外的生成接口
@app.post("/api/summarize")
async def generate_summary(req: SummaryRequest):
    if not req.text or not req.text.strip():
        raise HTTPException(status_code=400, detail="输入文本不能为空")
    
    # 动态构建停用词集
    stopwords = None
    if req.custom_stopwords:
        stopwords = set(req.custom_stopwords)

    # 实例化你写好的完美算法类
    algo = ImprovedTextRank(
        similarity_threshold=req.similarity_threshold,
        damping_factor=req.damping_factor,
        title_weight=req.title_weight,
        first_para_weight=req.first_para_weight,
        last_para_weight=req.last_para_weight,
        stopwords=stopwords
    )
    
    # 获取结果并返回
    try:
        result = algo.generate_summary(req.text, req.sentence_count)
        return result
    except Exception as e:
        raise HTTPException(status_code=500, detail=f"算法执行异常: {str(e)}")

if __name__ == "__main__":
    # 启动命令: uvicorn app:app --host 127.0.0.1 --port 8000
    uvicorn.run("app:app", host="127.0.0.1", port=8000, reload=True)