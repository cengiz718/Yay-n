package com.example.data.model

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class GitHubUser(
    val login: String = "",
    val name: String? = null,
    @Json(name = "avatar_url") val avatarUrl: String? = null,
    @Json(name = "public_repos") val publicRepos: Int = 0,
    @Json(name = "followers") val followers: Int = 0,
    @Json(name = "html_url") val htmlUrl: String = "",
    val bio: String? = null
)

@JsonClass(generateAdapter = true)
data class GitHubRepo(
    val id: Long = 0L,
    val name: String = "",
    @Json(name = "full_name") val fullName: String = "",
    val description: String? = null,
    @Json(name = "private") val repoPrivate: Boolean = false,
    @Json(name = "default_branch") val defaultBranch: String = "main",
    @Json(name = "html_url") val htmlUrl: String = "",
    @Json(name = "stargazers_count") val stargazersCount: Int = 0,
    @Json(name = "forks_count") val forksCount: Int = 0,
    val language: String? = null,
    @Json(name = "updated_at") val updatedAt: String? = null,
    val size: Long = 0L
)

@JsonClass(generateAdapter = true)
data class CreateRepoRequest(
    val name: String,
    val description: String = "",
    @Json(name = "private") val repoPrivate: Boolean = false,
    @Json(name = "auto_init") val autoInit: Boolean = true
)

@JsonClass(generateAdapter = true)
data class GitHubBranch(
    val name: String = "",
    val commit: BranchCommitRef = BranchCommitRef()
)

@JsonClass(generateAdapter = true)
data class BranchCommitRef(
    val sha: String = "",
    val url: String = ""
)

@JsonClass(generateAdapter = true)
data class GitRefResponse(
    val ref: String = "",
    @Json(name = "object") val refObject: GitRefObject = GitRefObject()
)

@JsonClass(generateAdapter = true)
data class GitRefObject(
    val sha: String = "",
    val type: String = ""
)

@JsonClass(generateAdapter = true)
data class CreateRefRequest(
    val ref: String,
    val sha: String
)

@JsonClass(generateAdapter = true)
data class GitHubContentItem(
    val name: String = "",
    val path: String = "",
    val sha: String = "",
    val size: Long = 0L,
    val type: String = "file",
    @Json(name = "download_url") val downloadUrl: String? = null,
    val content: String? = null,
    val encoding: String? = null,
    @Json(name = "html_url") val htmlUrl: String? = null
)

@JsonClass(generateAdapter = true)
data class PutFileRequest(
    val message: String,
    val content: String,
    val branch: String,
    val sha: String? = null
)

@JsonClass(generateAdapter = true)
data class PutFileResponse(
    val content: GitHubContentItem? = null,
    val commit: PutCommitInfo? = null
)

@JsonClass(generateAdapter = true)
data class PutCommitInfo(
    val sha: String = "",
    val message: String = ""
)

@JsonClass(generateAdapter = true)
data class DeleteFileRequest(
    val message: String,
    val sha: String,
    val branch: String
)

@JsonClass(generateAdapter = true)
data class GitHubCommit(
    val sha: String = "",
    @Json(name = "html_url") val htmlUrl: String = "",
    val commit: CommitDetail = CommitDetail()
)

@JsonClass(generateAdapter = true)
data class CommitDetail(
    val message: String = "",
    val author: CommitAuthor? = null
)

@JsonClass(generateAdapter = true)
data class CommitAuthor(
    val name: String = "",
    val date: String = ""
)

@JsonClass(generateAdapter = true)
data class GitHubPullRequest(
    val number: Int = 0,
    val title: String = "",
    val state: String = "open",
    @Json(name = "html_url") val htmlUrl: String = "",
    val head: PrBranchInfo = PrBranchInfo(),
    val base: PrBranchInfo = PrBranchInfo()
)

@JsonClass(generateAdapter = true)
data class PrBranchInfo(
    val ref: String = ""
)

@JsonClass(generateAdapter = true)
data class CreatePullRequestBody(
    val title: String,
    val body: String = "",
    val head: String,
    val base: String
)

@JsonClass(generateAdapter = true)
data class WorkflowRunsResponse(
    @Json(name = "total_count") val totalCount: Int = 0,
    @Json(name = "workflow_runs") val workflowRuns: List<GitHubWorkflowRun> = emptyList()
)

@JsonClass(generateAdapter = true)
data class GitHubWorkflowRun(
    val id: Long = 0L,
    val name: String? = null,
    val status: String = "",
    val conclusion: String? = null,
    @Json(name = "head_branch") val headBranch: String? = null,
    @Json(name = "html_url") val htmlUrl: String = "",
    @Json(name = "created_at") val createdAt: String? = null,
    @Json(name = "run_number") val runNumber: Int = 0
)

